package com.gp3.bloodconnect;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * AboutActivity — Week 6 (Nabila Nawrose Naomi)
 *
 * Credits / about screen for the faculty presentation:
 *   - Project name, course info, group members
 *   - Supervisor / faculty
 *   - Tools & technologies used
 *   - GitHub link
 */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        ImageButton btnBack = findViewById(R.id.btnAboutBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        TextView tvGithub = findViewById(R.id.tvGithubLink);
        if (tvGithub != null) {
            tvGithub.setOnClickListener(v -> {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/tahmidshafa/BloodConnect"));
                startActivity(browserIntent);
            });
        }
    }
}
