/*
 * Based on Google Project Gameface (Apache 2.0).
 * Modified by the Smart Gaze team in 2026 (renamed, extended and commented).
 */
package com.smartgaze.app;

import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

/*
 * [Urdu]
 * Tutorial screen: upar video, neeche har video ka icon. Icon dabao to us ki video chalti hai.
 */
/** The Tutorial page: a player, and under it one icon per {@link TutorialVideo}. */
public class TutorialActivity extends AppCompatActivity {

    private static final String STATE_VIDEO = "video";
    private static final String STATE_POSITION = "position";

    private VideoView videoView;
    private View playButton;
    private ViewGroup videoGrid;

    private TutorialVideo current = TutorialVideo.MOVE_CURSOR;
    private boolean playing;
    /** Where to continue, in ms, after the player was closed (app left, screen rotated). */
    private int resumeAt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tutorial);
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        setUpPlayer();
        addIcons();

        // The first video waits for a tap; nothing plays by itself.
        int position = 0;
        if (savedInstanceState != null) {
            current = TutorialVideo.values()[savedInstanceState.getInt(STATE_VIDEO)];
            position = savedInstanceState.getInt(STATE_POSITION);
        }
        show(current);
        resumeAt = position;

        findViewById(R.id.nextButton).setOnClickListener(v -> {
            startActivity(new Intent(this, PhoneStandActivity.class));
            finish();
        });
    }

    // Video player tayyar karo.
    private void setUpPlayer() {
        videoView = findViewById(R.id.videoView);
        playButton = findViewById(R.id.playButton);

        // The videos are silent, so leave the user's music alone.
        videoView.setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE);
        videoView.setOnPreparedListener(player -> {
            if (resumeAt > 0 || !playing) {
                videoView.seekTo(Math.max(resumeAt, 1)); // also draws a still picture when paused
            }
        });
        videoView.setOnInfoListener((player, what, extra) -> {
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                videoView.setBackground(null); // the cover hides the black box while loading
            }
            return false;
        });
        videoView.setOnCompletionListener(player -> {
            resumeAt = 0;
            setPlaying(false);
        });

        View.OnClickListener playOrPause = v -> {
            if (playing) {
                videoView.pause();
                resumeAt = videoView.getCurrentPosition();
            } else {
                videoView.start();
            }
            setPlaying(!playing);
        };
        videoView.setOnClickListener(playOrPause);
        playButton.setOnClickListener(playOrPause);
    }

    // Har video ka icon grid mein lagao.
    private void addIcons() {
        videoGrid = findViewById(R.id.videoGrid);
        for (TutorialVideo video : TutorialVideo.values()) {
            View tile = getLayoutInflater().inflate(R.layout.item_tutorial_video, videoGrid, false);
            ((ImageView) tile.findViewById(R.id.videoIcon)).setImageResource(video.icon);
            ((TextView) tile.findViewById(R.id.videoLabel)).setText(video.title);
            tile.setOnClickListener(v -> play(video));

            GridLayout.LayoutParams cell = (GridLayout.LayoutParams) tile.getLayoutParams();
            cell.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f); // equal columns
            cell.rowSpec = GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL);
            tile.setLayoutParams(cell);
            videoGrid.addView(tile);
        }
    }

    // Icon dabaya: us ki video shuru se chalao.
    private void play(TutorialVideo video) {
        show(video);
        videoView.start(); // starts as soon as the file is ready
        setPlaying(true);
    }

    /** Loads a video, paused at its start, and marks its icon. */
    private void show(TutorialVideo video) {
        current = video;
        resumeAt = 0;
        setPlaying(false);
        ((TextView) findViewById(R.id.videoTitle)).setText(video.title);
        ((TextView) findViewById(R.id.videoExplanation)).setText(video.explanation);
        for (int i = 0; i < videoGrid.getChildCount(); i++) {
            videoGrid.getChildAt(i).setSelected(i == video.ordinal());
        }
        videoView.setBackgroundColor(getColor(R.color.sg_bg));
        videoView.setVideoURI(
            Uri.parse("android.resource://" + getPackageName() + "/" + video.video));
    }

    private void setPlaying(boolean isPlaying) {
        playing = isPlaying;
        playButton.setVisibility(isPlaying ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onPause() {
        if (playing) {
            resumeAt = videoView.getCurrentPosition();
            videoView.pause();
            setPlaying(false);
        }
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_VIDEO, current.ordinal());
        outState.putInt(STATE_POSITION, resumeAt);
    }
}
