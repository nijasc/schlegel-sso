package dev.nilsschlegel.sso

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class ApplicationTest {
    @Test
    fun `an unknown api path answers with a json problem`() =
        testApplication {
            application { app(Wiring.inMemory()) }
            val response = client.get("/api/nothing")
            assertEquals(HttpStatusCode.NotFound, response.status)
            assertContains(response.bodyAsText(), "That does not exist.")
        }
}
