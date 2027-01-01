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

/*
 * [Urdu]
 * Tutorial ki videos ki list: har video ka icon, naam, chhoti si tafseel aur file.
 * Nayi video: res/raw mein mp4 rakho aur yahan ek line barhao, icon khud screen par aa jayega.
 */
/** The tutorial videos, in the order their icons appear on the Tutorial page. */
enum TutorialVideo {
    MOVE_CURSOR(R.raw.tutorial_move_cursor, R.drawable.sg_ic_cursor, "Move the cursor",
        "Move your head a little up, down, left or right. The cursor follows."),
    TRIPLE_BLINK(R.raw.tutorial_triple_blink, R.drawable.sg_ic_blink, "Blink to tap",
        "Put the cursor on something and blink three times to open it."),
    HOLD_STILL(R.raw.tutorial_hold_still, R.drawable.sg_ic_hold, "Turn the page",
        "Hold the cursor at the left or right edge of the home screen for 2 seconds."),
    CENTER_CURSOR(R.raw.tutorial_center_cursor, R.drawable.sg_ic_center, "Center the cursor",
        "Move your mouth to the right. The cursor jumps back to the middle."),
    REELS(R.raw.tutorial_reels, R.drawable.sg_ic_reels, "Scroll reels",
        "Hold the cursor on the up or down button for 2 seconds to change the reel."),
    OPEN_MENU(R.raw.tutorial_open_menu, R.drawable.sg_ic_menu, "Open the menu",
        "Hold the cursor on the menu button, at the bottom left, for 2 seconds."),
    BACK_BUTTON(R.raw.tutorial_back_button, R.drawable.sg_ic_back, "Go back",
        "Hold the cursor on the Back button, at the top left, for 2 seconds."),
    ADD_NUMBER(R.raw.tutorial_add_number, R.drawable.sg_ic_contact, "Add a number",
        "A caretaker saves a contact once. Then the menu can message or call that person.");

    final int video;
    final int icon;
    final String title;
    final String explanation;

    TutorialVideo(int video, int icon, String title, String explanation) {
        this.video = video;
        this.icon = icon;
        this.title = title;
        this.explanation = explanation;
    }
}
