/*
 * Copyright 2026 Smart Gaze team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.smartgaze.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.VideoView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

@RunWith(AndroidJUnit4.class)
public class TutorialActivityTest {

    private final ActivityController<TutorialActivity> controller =
        Robolectric.buildActivity(TutorialActivity.class).setup();
    private TutorialActivity activity = controller.get();

    private VideoView player() {
        return activity.findViewById(R.id.videoView);
    }

    private ViewGroup grid() {
        return activity.findViewById(R.id.videoGrid);
    }

    private String text(int id) {
        return ((TextView) activity.findViewById(id)).getText().toString();
    }

    private boolean playButtonShown() {
        return activity.findViewById(R.id.playButton).getVisibility() == View.VISIBLE;
    }

    @Test
    public void everyVideoHasAnIcon_andNothingPlaysByItself() {
        assertEquals(TutorialVideo.values().length, grid().getChildCount());
        assertFalse(player().isPlaying());
        assertTrue(playButtonShown());
    }

    @Test
    public void everyVideoHasItsOwnFile() {
        Set<Integer> files = new HashSet<>();
        for (TutorialVideo video : TutorialVideo.values()) {
            files.add(video.video);
        }
        assertEquals(TutorialVideo.values().length, files.size());
    }

    @Test
    public void tapIcon_playsThatVideo() {
        for (TutorialVideo video : TutorialVideo.values()) {
            grid().getChildAt(video.ordinal()).performClick();
            assertTrue(Shadows.shadowOf(player()).getVideoURIString().endsWith("/" + video.video));
            assertTrue(player().isPlaying());
            assertFalse(playButtonShown());
            assertEquals(video.title, text(R.id.videoTitle));
            assertEquals(video.explanation, text(R.id.videoExplanation));
            for (int i = 0; i < grid().getChildCount(); i++) {
                assertEquals(i == video.ordinal(), grid().getChildAt(i).isSelected());
            }
        }
    }

    @Test
    public void tapVideo_pausesAndPlaysAgain() {
        grid().getChildAt(0).performClick();
        activity.findViewById(R.id.videoView).performClick();
        assertFalse(player().isPlaying());
        assertTrue(playButtonShown());
        activity.findViewById(R.id.playButton).performClick();
        assertTrue(player().isPlaying());
        assertFalse(playButtonShown());
    }

    @Test
    public void leavingThePage_pausesTheVideo() {
        grid().getChildAt(0).performClick();
        controller.pause();
        assertFalse(player().isPlaying());
        assertTrue(playButtonShown());
    }

    @Test
    public void rotating_keepsTheChosenVideo() {
        grid().getChildAt(TutorialVideo.REELS.ordinal()).performClick();
        controller.recreate();
        activity = controller.get();
        assertEquals(TutorialVideo.REELS.title, text(R.id.videoTitle));
        assertTrue(grid().getChildAt(TutorialVideo.REELS.ordinal()).isSelected());
        assertFalse(player().isPlaying());
    }

    @Test
    public void next_opensThePhoneStandPage() {
        activity.findViewById(R.id.nextButton).performClick();
        assertEquals(PhoneStandActivity.class.getName(),
            Shadows.shadowOf((Application) ApplicationProvider.getApplicationContext())
                .getNextStartedActivity().getComponent().getClassName());
        assertTrue(activity.isFinishing());
    }
}
