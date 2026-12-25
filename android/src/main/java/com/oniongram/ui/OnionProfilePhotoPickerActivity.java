package com.oniongram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Lightweight transparent helper Activity that launches the Android gallery image picker
 * to upload a custom background photo for the user's profile header in onionGram.
 */
public class OnionProfilePhotoPickerActivity extends Activity {

    private static final int REQ_PICK_IMAGE = 9412;

    public static void launch(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(ctx, OnionProfilePhotoPickerActivity.class);
            if (!(ctx instanceof Activity)) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            ctx.startActivity(i);
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            startActivityForResult(pick, REQ_PICK_IMAGE);
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.setType("image/*");
                startActivityForResult(Intent.createChooser(fallback, "Выберите фото для фона профиля"), REQ_PICK_IMAGE);
            } catch (Throwable ignored) {
                finish();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_IMAGE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                boolean ok = OnionProfileBackdrop.saveProfilePhotoFromUri(this, uri);
                Toast.makeText(
                        this,
                        ok ? "Фото фона профиля установлено!" : "Не удалось загрузить фото",
                        Toast.LENGTH_SHORT
                ).show();
            }
        }
        finish();
    }
}
