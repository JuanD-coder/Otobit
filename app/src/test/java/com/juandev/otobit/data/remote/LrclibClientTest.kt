package com.juandev.otobit.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.io.IOException

class LrclibClientTest {

    private fun clientAnswering(code: Int, body: String) = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody("text/html".toMediaType())).build()
    }.build()

    @Test(expected = IOException::class)
    fun malformedSearchBody_surfacesAsIOException() = runTest {
        LrclibClient(clientAnswering(200, "<html>captive portal</html>")).search(query = "x")
    }

    @Test(expected = IOException::class)
    fun malformedGetBody_surfacesAsIOException() = runTest {
        LrclibClient(clientAnswering(200, """{"unexpected":true}""")).get("t", "a", "", 100.0)
    }
}
