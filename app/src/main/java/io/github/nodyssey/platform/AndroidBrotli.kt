package io.github.nodyssey.platform

import okhttp3.OkHttpClient
import okhttp3.brotli.BrotliInterceptor

/** Enables transparent Brotli negotiation and response decoding for Android-owned HTTP clients. */
internal fun OkHttpClient.Builder.addAndroidBrotliSupport(): OkHttpClient.Builder =
    addInterceptor(BrotliInterceptor)
