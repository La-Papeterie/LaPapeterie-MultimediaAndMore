package com.cinematv.client.gui;

import org.lwjgl.glfw.GLFW;

/**
 * MCEF ne reconnaît pas les touches du pavé numérique : on les envoie au navigateur comme les touches
 * équivalentes du clavier principal (le caractère tapé, lui, arrive normalement par charTyped).
 */
public final class Numpad {
    private Numpad() {}

    public static int key(int key) {
        if (key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_9) return GLFW.GLFW_KEY_0 + key - GLFW.GLFW_KEY_KP_0;
        return switch (key) {
            case GLFW.GLFW_KEY_KP_ENTER -> GLFW.GLFW_KEY_ENTER;
            case GLFW.GLFW_KEY_KP_DECIMAL -> GLFW.GLFW_KEY_PERIOD;
            case GLFW.GLFW_KEY_KP_DIVIDE -> GLFW.GLFW_KEY_SLASH;
            case GLFW.GLFW_KEY_KP_SUBTRACT -> GLFW.GLFW_KEY_MINUS;
            case GLFW.GLFW_KEY_KP_ADD, GLFW.GLFW_KEY_KP_EQUAL -> GLFW.GLFW_KEY_EQUAL;
            case GLFW.GLFW_KEY_KP_MULTIPLY -> GLFW.GLFW_KEY_8;
            default -> key;
        };
    }

    public static long scan(int key, long scan) {
        int k = key(key);
        return k == key ? scan : GLFW.glfwGetKeyScancode(k);
    }
}
