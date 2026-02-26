package com.android.pagexample;

import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.pagexample.demo.DemoActivity;

public class MainActivity extends AppCompatActivity implements SimpleListAdapter.ItemClickListener {

    private static final String[] items = new String[]{
            "0 - A Simple PAG Animation",
            "1 - Text Replacement",
            "2 - Image Replacement",
            "3 - Render Multiple PAG Files on A PAGView",
            "4 - Create PAGSurface through texture ID",
            "5 - Render an interval of the pag file",
            "6 - Render Multiple PAGImageView",
            "7 - Render PAGImageView in list",
            "8 - Render demo",
            "9 - Thumb",
            "10 - Preview",
            "11 - PAGView in RecyclerView"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(R.layout.activity_main);
        initView();
    }

    private void initView() {
        RecyclerView rv = findViewById(R.id.rv_);
        LinearLayoutManager linearLayoutManager = new LinearLayoutManager(this);
        linearLayoutManager.setOrientation(LinearLayoutManager.VERTICAL);
        rv.setLayoutManager(linearLayoutManager);
        rv.setAdapter(new SimpleListAdapter(items, this));
    }

    @Override
    public void onItemClick(int position) {
        switch (position) {
            case 0:
            case 1:
            case 2:
            case 3:
            case 5:
                goToAPIsDetail(position);
                break;
            case 4:
                goToTestDetail(position);
                break;
            case 6:
                startActivity(new Intent(MainActivity.this, MultiplePAGImageViewActivity.class));
                break;
            case 7:
                startActivity(new Intent(MainActivity.this, PAGImageViewListActivity.class));
                break;
            case 8:
                startActivity(new Intent(MainActivity.this, DemoActivity.class));
                break;
            case 9:
                startActivity(new Intent(MainActivity.this, ThumbListActivity.class));
                break;
            case 10:
                startActivity(new Intent(MainActivity.this, PreviewActivity.class));
                break;
            case 11:
                startActivity(new Intent(MainActivity.this, DetailActivity.class));
                break;
            default:
                break;
        }
    }

    private void goToAPIsDetail(int position) {
        Intent intent = new Intent(MainActivity.this, APIsDetailActivity.class);
        intent.putExtra("API_TYPE", position);
        startActivity(intent);
    }

    private void goToTestDetail(int position) {
        Intent intent = new Intent(MainActivity.this, TextureDemoActivity.class);
        intent.putExtra("API_TYPE", position);
        startActivity(intent);
    }
}
