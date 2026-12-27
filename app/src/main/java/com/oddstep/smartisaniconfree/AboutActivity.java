package com.oddstep.smartisaniconfree;

import android.app.Activity;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * 关于页标题与入口均为「为什么我要做这个免费开源软件」。
 * 正文与全部 20 张证据图片来自 ODDSTEP/Smartisan-original-launcher 的 README。
 */
public class AboutActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        setTitle(R.string.about_entry);

        LinearLayout container = findViewById(R.id.about_container);

        TextView statement = new TextView(this);
        statement.setText(R.string.statement);
        statement.setTextSize(16f);
        statement.setLineSpacing(4f, 1.5f);
        statement.setTextColor(0xFF222222);
        container.addView(statement);

        TextView divider = new TextView(this);
        divider.setText("证据截图（共 20 张）");
        divider.setTextSize(13f);
        divider.setTextColor(0xFF888888);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.topMargin = 24;
        dp.bottomMargin = 12;
        divider.setLayoutParams(dp);
        container.addView(divider);

        AssetManager assets = getAssets();
        String[] names;
        try {
            names = assets.list("evidence");
        } catch (IOException e) {
            names = new String[0];
        }
        if (names != null) {
            Arrays.sort(names);
            for (String name : names) {
                Bitmap bmp = loadAsset(assets, "evidence/" + name);
                if (bmp == null) continue;
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(bmp);
                iv.setAdjustViewBounds(true);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = 20;
                iv.setLayoutParams(lp);
                container.addView(iv);
            }
        }

        TextView footer = new TextView(this);
        footer.setText("图标库：ODDSTEP/smartisan-icons\n声明原文：ODDSTEP/Smartisan-original-launcher");
        footer.setTextSize(12f);
        footer.setTextColor(0xFF888888);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.topMargin = 16;
        footer.setLayoutParams(fp);
        container.addView(footer);
    }

    private Bitmap loadAsset(AssetManager assets, String path) {
        try (InputStream in = assets.open(path)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException e) {
            return null;
        }
    }
}
