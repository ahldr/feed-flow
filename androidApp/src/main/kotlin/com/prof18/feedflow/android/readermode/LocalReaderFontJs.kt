package com.prof18.feedflow.android.readermode

import java.util.Base64

internal fun localReaderFontJs(bytes: ByteArray): String {
    val encodedFont = Base64.getEncoder().encodeToString(bytes)
    return """
        (function() {
          var faceStyle = document.getElementById("__feedflow_font_face_style");
          if (!faceStyle) {
            faceStyle = document.createElement("style");
            faceStyle.id = "__feedflow_font_face_style";
            document.head.appendChild(faceStyle);
          }
          faceStyle.textContent = "@font-face { font-family: 'FeedFlow Local'; " +
            "src: url(data:font/ttf;base64,$encodedFont) format('truetype'); " +
            "font-style: normal; font-weight: normal; font-display: swap; }";

          var familyStyle = document.getElementById("__feedflow_font_family_style");
          if (!familyStyle) {
            familyStyle = document.createElement("style");
            familyStyle.id = "__feedflow_font_family_style";
            document.head.appendChild(familyStyle);
          }
          familyStyle.textContent =
            "body, #__content, h1, h2, h3, h4, h5, h6 { font-family: 'FeedFlow Local', serif; }";
        })();
    """.trimIndent()
}
