package com.minephone.client.web;

/** Ce qu'on demande à une page web, qu'elle vienne de notre navigateur ou d'un autre mod (télé CinemaTV). */
public interface Page {
    String getURL();

    void executeJavaScript(String js, String url, int line);
}
