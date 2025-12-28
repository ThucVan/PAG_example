package com.android.pagexample.demo

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.pagexample.demo.DemoActivity.Companion.FRAME_RATE
import com.android.pagexample.demo.DemoActivity.Companion.IFRAME_INTERVAL
import com.android.pagexample.demo.DemoActivity.Companion.MIME_TYPE
import com.android.pagexample.demo.DemoActivity.Companion.TAG
import com.android.pagexample.demo.DemoActivity.Companion.VERBOSE
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import android.media.MediaExtractor
import android.media.MediaPlayer
import com.arthenica.ffmpegkit.FFprobeKit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.libpag.PAGFile
import org.libpag.PAGPlayer
import org.libpag.PAGSurface
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import javax.inject.Inject

@HiltViewModel
class ExportViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ViewModel() {
    private val _exportChanner = Channel<String>(Channel.BUFFERED)
    val exportChannel = _exportChanner.receiveAsFlow()

    private var mEncoder: MediaCodec? = null
    private var mMuxer: MediaMuxer? = null

    private var mBufferInfo: MediaCodec.BufferInfo? = null
    private var pagPlayer: PAGPlayer? = null
    private var mTrackIndex = 0
    private var mMuxerStarted = false

    fun exportMp4(pagFile: PAGFile, audioUri: Uri) {
        viewModelScope.launch {
            val timeStart = System.currentTimeMillis()
            val result = withContext(Dispatchers.IO) {
                val videoPath = prepareEncoder(pagFile)
                val totalFrames = (pagFile.duration() * pagFile.frameRate() / 1000000).toInt()
                for (i in 0..<totalFrames) {
                    // Feed any pending encoder output into the muxer.
                    drainEncoder(false)
                    generateSurfaceFrame(pagFile,i)
                    if (VERBOSE) Log.d(
                        TAG,
                        "sending frame " + i + " to encoder"
                    )
                }
                drainEncoder(true)
                releaseEncoder()

                val audioFile = copyAudio(audioUri)
                val outputFile = File(context.filesDir, "result.mp4")
                outputFile.createNewFile()

                if (!File(videoPath).exists()) {
                    Log.e(TAG, "Video file không tồn tại: $videoPath")
                }
                val videoSize = File(videoPath).length() / (1024 * 1024) // MB
                Log.d(TAG, "Video file size: $videoSize MB")

                if (!File(audioFile.absolutePath).exists()) {
                    Log.e(TAG, "Audio file không tồn tại: ${audioFile.absolutePath}")
                }
                val audioSize = audioFile.length() / (1024 * 1024) // MB
                Log.d(TAG, "Audio file size: $audioSize MB")

                val probeSession = FFprobeKit.execute("-i $videoPath -show_format -show_streams -print_format json")
                val probeOutput = probeSession.output
                Log.d(TAG, "FFprobe output: $probeOutput")

                if (probeSession.returnCode.isValueError) {
                    Log.e(TAG, "FFprobe failed: ${probeSession.failStackTrace}")
                    // Ở đây bạn có thể return hoặc alert user file invalid
                }

                val mediaPlayer = MediaPlayer()
                try {
                    mediaPlayer.setDataSource(videoPath)
                    mediaPlayer.prepare()
                    Log.d(TAG, "MP4 valid, duration: ${mediaPlayer.duration}ms")
                } catch (e: Exception) {
                    Log.e(TAG, "MediaPlayer $videoPath error: ${e.message}")
                } finally {
                    mediaPlayer.release()
                }

                val file = File(videoPath)
                val bytes = ByteArray(32)  // Đọc 32 bytes đầu
                FileInputStream(file).use { it.read(bytes) }
                Log.d(TAG, "Hex dump đầu file: ${bytes.joinToString(" ") { "%02x".format(it) }}")

                val repairedPath = File(context.cacheDir, "repaired_test.mp4").absolutePath
                File(repairedPath).createNewFile()
                val fileSize = File(videoPath).length()
                val repairCommand = arrayOf(
                    "-y",
                    "-probesize", fileSize.toString(),  // Đọc full size
                    "-analyzeduration", "2147483647",   // Max analyze
                    "-fflags", "+ignidx+nobuffer",      // Ignore index, no buffer
                    "-i", videoPath,
                    "-c", "copy",
                    "-movflags", "+faststart",
                    repairedPath
                )

                val command = arrayOf(
                    "-y",
                    "-i", videoPath,
                    "-i", audioFile.absolutePath,
                    "-c:v", "copy",          // Copy video stream, không re-encode
                    "-c:a", "aac",           // Encode audio thành AAC
                    "-map", "0:v:0",         // Lấy video từ file đầu tiên
                    "-map", "1:a:0",         // Lấy audio từ file thứ hai
                    "-shortest",             // Kết thúc khi stream ngắn hơn kết thúc (video)
                    outputFile.absolutePath
                )

                // Sử dụng executeAsync với mảng trực tiếp
                FFmpegKit.executeAsync(command.joinToString(" "),
                    { session ->
                        val returnCode = session.returnCode
                        val state = session.state
                        val failStackTrace = session.failStackTrace
                        val duration = session.duration

                        Log.d(TAG, "Session returnCode: $returnCode")
                        Log.d(TAG, "Session state: $state")
                        Log.d(TAG, "Session duration: $duration")

                        if (ReturnCode.isSuccess(returnCode)) {
                            Log.d(TAG, "✅ Merge successful")
                            if (outputFile.exists() && outputFile.length() > 0) {
                                val fileSizeMB = outputFile.length() / (1024 * 1024)
                                Log.d(TAG, "Output file created: ${outputFile.absolutePath}")
                                Log.d(TAG, "File size: ${fileSizeMB} MB")
                            } else {
                                Log.e(TAG, "❌ Output file not created or empty")
                            }
                        } else {
                            val output = session.output ?: "No output"
                            val error = session.failStackTrace ?: output
                            Log.e(TAG, "❌ FFmpeg error: $error")

                            // In ra cụ thể từng dòng log
                            session.logs?.forEach { log ->
                                Log.e(TAG, "FFmpeg log: ${log.message}")
                            }
                        }
                    },
                    { log ->
                        // Log callback
                        Log.d(TAG, "FFmpeg log: ${log.message}")
                        parseProgressFromLog(log.message)
                    },
                    null
                )


                val duration = System.currentTimeMillis() - timeStart
                val totalSeconds = duration / 1000
                val minutes = totalSeconds / 60
                val seconds = totalSeconds % 60
                String.format("%02d:%02d", minutes, seconds)
            }
            _exportChanner.send(result)
        }
    }

    private fun prepareEncoder(pagFile: PAGFile): String {
        mBufferInfo = MediaCodec.BufferInfo()
        var width = pagFile.width()
        var height = pagFile.height()
        if (width % 2 == 1) {
            width--
        }
        if (height % 2 == 1) {
            height--
        }

        val format = MediaFormat.createVideoFormat(MIME_TYPE, width, height)
        format.setInteger(
            MediaFormat.KEY_COLOR_FORMAT,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
        )
        format.setInteger(MediaFormat.KEY_BIT_RATE, mBitRate)
        format.setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, IFRAME_INTERVAL)
        try {
            mEncoder = MediaCodec.createEncoderByType(MIME_TYPE)
        } catch (e: IOException) {
            e.printStackTrace()
        }
        mEncoder?.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)

        if (pagPlayer == null) {
            val pagSurface = PAGSurface.FromSurface(mEncoder?.createInputSurface())
            pagPlayer = PAGPlayer()
            pagPlayer?.surface = pagSurface
            pagPlayer?.composition = pagFile
            pagPlayer?.progress = 0.0
        }

        mEncoder?.start()
        val outputPath = File(
            context.cacheDir,
            "test.mp4"
        ).toString()
        Log.d(TAG, "video output file is " + outputPath)
        try {
            mMuxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (ioe: IOException) {
            Log.e(TAG, "MediaMuxer creation failed", ioe)
            throw RuntimeException("MediaMuxer creation failed", ioe)
        }

        mTrackIndex = -1
        mMuxerStarted = false
        return outputPath
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val TIMEOUT_USEC = (10000 * 60 / FRAME_RATE)
        if (VERBOSE) Log.d(
            TAG,
            "drainEncoder(" + endOfStream + ")"
        )

        mEncoder?.let { mEncoder ->
            mBufferInfo?.let { mBufferInfo ->
                mMuxer?.let { mMuxer ->
                    if (endOfStream) {
                        if (VERBOSE) Log.d(TAG, "sending EOS to encoder")
                        mEncoder.signalEndOfInputStream()
                    }

                    var encoderOutputBuffers: Array<ByteBuffer> = mEncoder.outputBuffers
                    while (true) {
                        val encoderStatus: Int =
                            mEncoder.dequeueOutputBuffer(mBufferInfo, TIMEOUT_USEC.toLong())
                        if (encoderStatus == MediaCodec.INFO_TRY_AGAIN_LATER) {
                            // no output available yet
                            if (!endOfStream) {
                                break // out of while
                            } else {
                                if (VERBOSE) Log.d(
                                    TAG,
                                    "no output available, spinning to await EOS"
                                )
                            }
                        } else if (encoderStatus == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                            // not expected for an encoder
                            encoderOutputBuffers = mEncoder.outputBuffers
                        } else if (encoderStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            // should happen before receiving buffers, and should only happen once
                            if (mMuxerStarted) {
                                throw java.lang.RuntimeException("format changed twice")
                            }
                            val newFormat: MediaFormat = mEncoder.outputFormat
                            Log.d(TAG, "encoder output format changed: " + newFormat)

                            // now that we have the Magic Goodies, start the muxer
                            mTrackIndex = mMuxer.addTrack(newFormat)
                            mMuxer.start()
                            mMuxerStarted = true
                        } else if (encoderStatus < 0) {
                            Log.w(
                                TAG, "unexpected result from encoder.dequeueOutputBuffer: " +
                                        encoderStatus
                            )
                            // let's ignore it
                        } else {
                            val encodedData = encoderOutputBuffers[encoderStatus]
                            if (encodedData == null) {
                                throw java.lang.RuntimeException(
                                    "encoderOutputBuffer " + encoderStatus +
                                            " was null"
                                )
                            }

                            if ((mBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                // The codec config data was pulled out and fed to the muxer when we got
                                // the INFO_OUTPUT_FORMAT_CHANGED status.  Ignore it.
                                if (VERBOSE) Log.d(
                                    TAG,
                                    "ignoring BUFFER_FLAG_CODEC_CONFIG"
                                )
                                mBufferInfo.size = 0
                            }

                            if (mBufferInfo.size != 0) {
                                if (!mMuxerStarted) {
                                    throw java.lang.RuntimeException("muxer hasn't started")
                                }
                                // adjust the ByteBuffer values to match BufferInfo (not needed?)
                                encodedData.position(mBufferInfo.offset)
                                encodedData.limit(mBufferInfo.offset + mBufferInfo.size)

                                mMuxer.writeSampleData(mTrackIndex, encodedData, mBufferInfo)
                                if (VERBOSE) Log.d(
                                    TAG,
                                    "sent " + mBufferInfo.size + " bytes to muxer"
                                )
                            }

                            mEncoder.releaseOutputBuffer(encoderStatus, false)

                            if ((mBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                if (!endOfStream) {
                                    Log.w(TAG, "reached end of stream unexpectedly")
                                } else {
                                    if (VERBOSE) Log.d(
                                        TAG,
                                        "end of stream reached"
                                    )
                                }
                                break // out of while
                            }
                        }
                    }
                }
            }
        }
    }

    private fun generateSurfaceFrame(pagFile: PAGFile, frameIndex: Int) {
        pagPlayer?.let { pagPlayer ->
            val totalFrames = (pagFile.duration() * pagFile.frameRate() / 1000000).toInt()
            val progress = frameIndex % totalFrames * 1.0f / totalFrames
            pagPlayer.progress = progress.toDouble()
            pagPlayer.flush()
        }
    }

    private fun copyAudio(audioUri: Uri): File {
        var inputStream: InputStream? = null
        var outputStream: FileOutputStream? = null
        val outputFile = File(context.cacheDir, "audio.mp3")

        try {
            // Mở InputStream từ URI
            inputStream = context.contentResolver.openInputStream(audioUri)
                ?: throw IllegalStateException("Cannot open input stream from URI")

            // Mở OutputStream cho file đích
            outputStream = FileOutputStream(outputFile)

            // Buffer cho copy (8KB)
            val buffer = ByteArray(8 * 1024)
            var bytesRead: Int
            var totalBytes = 0L

            // Copy với progress callback (nếu cần)
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                outputStream.write(buffer, 0, bytesRead)
                totalBytes += bytesRead

                // Có thể emit progress ở đây
                // val progress = (totalBytes.toFloat() / fileSize) * 100
            }

            outputStream.flush()

        } finally {
            inputStream?.close()
            outputStream?.close()
        }

        return outputFile
    }

    private fun parseProgressFromLog(log: String?) {
        log?.let {
            // Tìm time trong log: ví dụ: "time=00:00:12.34"
            val timeRegex = Regex("time=(\\d+:\\d+:\\d+\\.\\d+)")
            val match = timeRegex.find(it)

            match?.groups?.get(1)?.value?.let { timeStr ->
                // Chuyển time string thành seconds
                val parts = timeStr.split(":")
                if (parts.size == 3) {
                    val hours = parts[0].toDoubleOrNull() ?: 0.0
                    val minutes = parts[1].toDoubleOrNull() ?: 0.0
                    val seconds = parts[2].toDoubleOrNull() ?: 0.0
                    val totalSeconds = hours * 3600 + minutes * 60 + seconds

                    // Cần biết total duration để tính progress
                    // Ở đây chỉ demo, thực tế cần biết duration từ trước
                    // callback.onProgress(progress)
                    Log.d(TAG, "parseProgressFromLog: $totalSeconds")
                }
            }
        }
    }

    /**
     * Releases encoder resources.  May be called after partial / failed initialization.
     */
    private fun releaseEncoder() {
        if (mEncoder != null) {
            mEncoder!!.stop()
            mEncoder!!.release()
            mEncoder = null
        }
        if (mMuxer != null) {
            mMuxer?.stop()
            mMuxer = null
        }
        pagPlayer = null
    }

    companion object {
        private const val mBitRate = 8000000
    }
}