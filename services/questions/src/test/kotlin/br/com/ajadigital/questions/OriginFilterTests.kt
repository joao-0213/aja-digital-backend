package br.com.ajadigital.questions

import br.com.ajadigital.questions.shared.adapters.`in`.filters.OriginFilter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

class OriginFilterTests {
    private val filter = OriginFilter("http://127.0.0.1:3000")

    @Test
    fun `allows terminal and configured origin requests`() {
        val terminalChain = MockFilterChain()
        filter.doFilter(MockHttpServletRequest("GET", "/api/v1/health"), MockHttpServletResponse(), terminalChain)
        assertNotNull(terminalChain.request)
        val request = MockHttpServletRequest("GET", "/api/v1/health").apply { addHeader("Origin", "http://127.0.0.1:3000") }
        val response = MockHttpServletResponse()
        val chain = MockFilterChain()
        filter.doFilter(request, response, chain)
        assertEquals("http://127.0.0.1:3000", response.getHeader("Access-Control-Allow-Origin"))
        assertNotNull(chain.request)
    }

    @Test
    fun `rejects unconfigured origin without cors headers`() {
        val request = MockHttpServletRequest("GET", "/api/v1/health").apply { addHeader("Origin", "https://untrusted.example") }
        val response = MockHttpServletResponse()
        val chain = MockFilterChain()
        filter.doFilter(request, response, chain)
        assertEquals(403, response.status)
        assertEquals("FORBIDDEN", response.contentAsString.let { Regex(""""code":"([^"]+)"""").find(it)?.groupValues?.get(1) })
        assertNull(chain.request)
        assertNull(response.getHeader("Access-Control-Allow-Origin"))
    }

    @Test
    fun `answers practice preflight and exposes safe download headers`() {
        val request = MockHttpServletRequest("OPTIONS", "/api/v1/questions/q1/practice").apply {
            addHeader("Origin", "http://127.0.0.1:3000")
            addHeader("Access-Control-Request-Method", "POST")
            addHeader("Access-Control-Request-Headers", "content-type")
        }
        val response = MockHttpServletResponse()
        val chain = MockFilterChain()
        filter.doFilter(request, response, chain)
        assertEquals(204, response.status)
        assertEquals("POST", response.getHeader("Access-Control-Allow-Methods"))
        assertEquals("content-type", response.getHeader("Access-Control-Allow-Headers"))
        assertNull(chain.request)

        val download = MockHttpServletResponse()
        filter.doFilter(MockHttpServletRequest("GET", "/api/v1/questions/q1").apply {
            addHeader("Origin", "http://127.0.0.1:3000")
        }, download, MockFilterChain())
        assertEquals("Content-Disposition, X-Content-Type-Options", download.getHeader("Access-Control-Expose-Headers"))
    }

    @Test
    fun `requires allowed origin for public writes and exempts private calls`() {
        val deniedResponse = MockHttpServletResponse()
        val deniedChain = MockFilterChain()
        filter.doFilter(MockHttpServletRequest("POST", "/api/v1/questions/q1/practice"), deniedResponse, deniedChain)
        assertEquals(403, deniedResponse.status)
        assertNull(deniedChain.request)

        val privateChain = MockFilterChain()
        filter.doFilter(MockHttpServletRequest("POST", "/internal/v1/snapshots"), MockHttpServletResponse(), privateChain)
        assertNotNull(privateChain.request)
    }
}
