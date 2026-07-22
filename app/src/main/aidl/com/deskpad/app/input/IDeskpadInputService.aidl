package com.deskpad.app.input;

oneway interface IDeskpadInputService {
    void destroy() = 16777114;
    void movePointer(float dx, float dy, float x, float y, int displayId) = 1;
    void tap(float x, float y, int displayId, boolean doubleTap) = 2;
    void scroll(float vertical, float horizontal, float x, float y, int displayId) = 3;
    void typeText(String text, int displayId) = 4;
    void pressKey(int keyCode, int displayId) = 5;
}
