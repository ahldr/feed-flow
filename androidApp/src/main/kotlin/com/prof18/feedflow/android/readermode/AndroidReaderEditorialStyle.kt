package com.prof18.feedflow.android.readermode

internal fun String.withAndroidReaderEditorialStyle(): String =
    replaceFirst("</style>", "$androidReaderEditorialStyle\n</style>")

internal val androidReaderEditorialStyle = """
    body > h1 {
        box-sizing: border-box;
        padding: 0 20px;
        margin: 24px auto 18px;
        line-height: 1.12;
        letter-spacing: -0.02em;
        font-weight: 700;
    }

    #__content {
        box-sizing: border-box;
        padding: 0 20px 20px;
    }

    #__content > p {
        margin: 0 0 1.15em;
    }

    #__content h2, #__content h3 {
        line-height: 1.2;
        letter-spacing: -0.01em;
        margin-top: 1.5em;
    }

    .__hero {
        border-radius: 0;
    }

    blockquote {
        border-radius: 0;
    }
""".trimIndent()
