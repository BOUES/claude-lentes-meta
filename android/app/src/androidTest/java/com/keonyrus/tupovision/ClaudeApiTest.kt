package com.keonyrus.tupovision

import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The Claude client on a real Android runtime against an imitation of the API; no key, no cost. */
class ClaudeApiTest {
  private val server = MockWebServer()
  private val noPhoto: suspend () -> ClaudeApi.Photo = { error("no photo expected") }

  @Before
  fun start() {
    server.start()
    ClaudeApi.baseUrl = server.url("/").toString().trimEnd('/')
  }

  @After
  fun stop() {
    ClaudeApi.forget()
    ClaudeApi.baseUrl = null
    server.shutdown()
  }

  private fun sse(stop: String, vararg blocks: Pair<String, List<String>>): MockResponse {
    val out = StringBuilder()
    fun event(type: String, json: String) = out.append("event: $type\ndata: $json\n\n")
    event("message_start", """{"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":1}}}""")
    blocks.forEachIndexed { i, (start, deltas) ->
      event("content_block_start", """{"type":"content_block_start","index":$i,"content_block":$start}""")
      deltas.forEach { event("content_block_delta", """{"type":"content_block_delta","index":$i,"delta":$it}""") }
      event("content_block_stop", """{"type":"content_block_stop","index":$i}""")
    }
    event("message_delta", """{"type":"message_delta","delta":{"stop_reason":"$stop","stop_sequence":null},"usage":{"output_tokens":9}}""")
    event("message_stop", """{"type":"message_stop"}""")
    return MockResponse().setHeader("Content-Type", "text/event-stream").setBody(out.toString())
  }

  private fun text(vararg parts: String) =
      """{"type":"text","text":""}""" to parts.map { """{"type":"text_delta","text":${JSONObject.quote(it)}}""" }

  private val thinking =
      """{"type":"thinking","thinking":"","signature":""}""" to
          listOf("""{"type":"signature_delta","signature":"SIG"}""")
  private val photoCall =
      """{"type":"tool_use","id":"toolu_1","name":"take_photo","input":{}}""" to
          listOf("""{"type":"input_json_delta","partial_json":"{}"}""")

  private fun request() = server.takeRequest(5, TimeUnit.SECONDS)!!

  @Test
  fun streamsSentencesAndSendsHistory() = runBlocking {
    server.enqueue(sse("end_turn", thinking, text("Son noventa ", "y seis. ¿Algo", " más, Claude?")))
    val heard = ArrayList<String>()
    val answer =
        ClaudeApi.ask("test-key", "claude-haiku-5-5", listOf(Turn("hola", "¡Hola!")), "¿doce por ocho?", null, noPhoto) { heard += it }
    assertEquals(listOf("Son noventa y seis.", "¿Algo más, Claude?"), heard)
    assertEquals("Son noventa y seis. ¿Algo más, Claude?", answer)
    val sent = request()
    assertEquals("Bearer test-key", sent.getHeader("Authorization"))
    val body = JSONObject(sent.body.readUtf8())
    assertEquals("claude-haiku-5-5", body.getString("model"))
    assertEquals("low", body.getJSONObject("output_config").getString("effort"))
    assertTrue(body.getBoolean("stream"))
    assertFalse(body.has("fallbacks"))
    assertEquals(3, body.getJSONArray("messages").length())
  }

  @Test
  fun takesPhotoWhenClaudeAsks() = runBlocking {
    server.enqueue(sse("tool_use", thinking, photoCall))
    server.enqueue(sse("end_turn", text("Es una taza roja.")))
    var photos = 0
    val answer =
        ClaudeApi.ask("k", "claude-sonnet-5-6", emptyList(), "¿de qué color es?", null, { photos++; ClaudeApi.Photo(byteArrayOf(1, 2, 3), "") }) {}
    assertEquals("Es una taza roja.", answer)
    assertEquals(1, photos)
    val first = request()
    assertEquals("default", JSONObject(first.body.readUtf8()).getString("fallbacks"))
    assertTrue(first.getHeader("anthropic-beta")!!.contains("server-side-fallback-2026-07-01"))
    val messages = JSONObject(request().body.readUtf8()).getJSONArray("messages")
    val back = messages.getJSONObject(1).getJSONArray("content")
    assertEquals("SIG", back.getJSONObject(0).getString("signature"))
    val result = messages.getJSONObject(2).getJSONArray("content").getJSONObject(0)
    assertEquals("toolu_1", result.getString("tool_use_id"))
    assertEquals("AQID", result.getJSONArray("content").getJSONObject(0).getJSONObject("source").getString("data"))
  }

  @Test
  fun sendsPhotoWithTheQuestion() = runBlocking {
    server.enqueue(sse("end_turn", text("Una llave.")))
    ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "¿qué es esto?", ClaudeApi.Photo(byteArrayOf(1, 2, 3), ""), noPhoto) {}
    val content = JSONObject(request().body.readUtf8()).getJSONArray("messages").getJSONObject(0).getJSONArray("content")
    assertEquals("image", content.getJSONObject(0).getString("type"))
    assertEquals("text", content.getJSONObject(1).getString("type"))
  }

  @Test
  fun looksThingsUpOnThePhone() = runBlocking {
    val call =
        """{"type":"tool_use","id":"toolu_2","name":"read_calendar","input":{}}""" to
            listOf("""{"type":"input_json_delta","partial_json":"{\"from\":\"2026-12-26\"}"}""")
    server.enqueue(sse("tool_use", thinking, call))
    server.enqueue(sse("end_turn", text("Tienes dentista a las diez.")))
    var asked = emptyMap<String, String>()
    val tool = ClaudeApi.DataTool("read_calendar", "Calendar", mapOf("from" to "day"), listOf("from")) { asked = it; "10:00 Dentista" }
    val answer = ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "¿qué tengo mañana?", null, noPhoto, listOf(tool)) {}
    assertEquals("Tienes dentista a las diez.", answer)
    assertEquals(mapOf("from" to "2026-12-26"), asked)
    val tools = JSONObject(request().body.readUtf8()).getJSONArray("tools")
    assertEquals(2, tools.length())
    val schema = tools.getJSONObject(1).getJSONObject("input_schema")
    assertEquals("string", schema.getJSONObject("properties").getJSONObject("from").getString("type"))
    assertEquals("from", schema.getJSONArray("required").getString(0))
    val back = JSONObject(request().body.readUtf8()).getJSONArray("messages").getJSONObject(2)
    val result = back.getJSONArray("content").getJSONObject(0)
    assertEquals("toolu_2", result.getString("tool_use_id"))
    assertTrue(result.toString().contains("10:00 Dentista"))
  }

  @Test
  fun searchesTheWeb() = runBlocking {
    val search =
        """{"type":"server_tool_use","id":"srvtoolu_1","name":"web_search","input":{}}""" to
            listOf("""{"type":"input_json_delta","partial_json":"{\"query\":\"clima Santiago\"}"}""")
    val found =
        """{"type":"web_search_tool_result","tool_use_id":"srvtoolu_1","content":[{"type":"web_search_result","url":"https://example.com/clima","title":"Clima","encrypted_content":"abc","page_age":null}]}""" to emptyList<String>()
    val cited =
        """{"type":"text","text":"","citations":[]}""" to
            listOf(
                """{"type":"text_delta","text":"No va a llover hoy."}""",
                """{"type":"citations_delta","citation":{"type":"web_search_result_location","url":"https://example.com/clima","title":"Clima","encrypted_index":"x","cited_text":"Despejado"}}""",
            )
    // The search takes long: the API pauses, and the same reply goes back.
    server.enqueue(sse("pause_turn", text("Lo busco ahora."), search, found))
    server.enqueue(sse("end_turn", cited))
    var searches = 0
    val sources = ArrayList<ClaudeApi.Source>()
    val heard = ArrayList<String>()
    val web = ClaudeApi.Web({ searches++ }, { sources += it })
    ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "¿llueve?", null, noPhoto, web = web) { heard += it }
    assertEquals(listOf("Lo busco ahora.", "No va a llover hoy."), heard)
    assertEquals(1, searches)
    assertEquals(listOf(ClaudeApi.Source("Clima", "https://example.com/clima", "Despejado")), sources)
    val tools = JSONObject(request().body.readUtf8()).getJSONArray("tools")
    val tool = tools.getJSONObject(tools.length() - 1)
    assertEquals("web_search_20260318", tool.getString("type"))
    assertEquals(2, tool.getInt("max_uses"))
    assertEquals("direct", tool.getJSONArray("allowed_callers").getString(0))
    val back = JSONObject(request().body.readUtf8()).getJSONArray("messages").getJSONObject(1).getJSONArray("content")
    assertEquals("abc", back.getJSONObject(2).getJSONArray("content").getJSONObject(0).getString("encrypted_content"))
  }

  @Test
  fun answersWhenSearchIsDisabled() = runBlocking {
    server.enqueue(
        MockResponse().setResponseCode(400).setHeader("Content-Type", "application/json")
            .setBody("""{"type":"error","error":{"type":"invalid_request_error","message":"Web search is not enabled for this organization"}}"""),
    )
    server.enqueue(sse("end_turn", text("No puedo buscarlo.")))
    assertEquals("No puedo buscarlo.", ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "¿llueve?", null, noPhoto, web = ClaudeApi.Web()) {})
    request()
    val again = request().body.readUtf8()
    assertFalse(again.contains("web_search_20260318"))
  }

  @Test
  fun keepsWhatWasLookedUp() = runBlocking {
    server.enqueue(sse("end_turn", text("En el centro.")))
    val history = listOf(Turn("¿qué tengo mañana?", "Dentista a las diez.", null, "10:00 Dentista (place: Centro)"))
    ClaudeApi.ask("k", "claude-haiku-5-5", history, "¿dónde?", null, noPhoto) {}
    val first = JSONObject(request().body.readUtf8()).getJSONArray("messages").getJSONObject(0).getJSONArray("content")
    assertEquals(2, first.length())
    assertTrue(first.getJSONObject(1).getString("text").contains("place: Centro"))
  }

  @Test
  fun remembersWithoutAnotherRequest() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val call =
        """{"type":"tool_use","id":"toolu_3","name":"remember","input":{}}""" to
            listOf("""{"type":"input_json_delta","partial_json":"{\"fact\":\"Es vegetariano\",\"replaces\":4}"}""")
    server.enqueue(sse("tool_use", text("Anotado."), call))
    var saved = emptyMap<String, String>()
    val remember = Memory.tools(context).first { it.name == "remember" }
    val tool = ClaudeApi.DataTool(remember.name, remember.description, remember.inputs, remember.required, remember.quiet) { saved = it; "Saved." }
    val facts = listOf(Memory.Fact(4, "Come de todo"))
    assertEquals("Anotado.", ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "ya soy vegetariano", null, noPhoto, listOf(tool), facts) {})
    assertEquals(mapOf("fact" to "Es vegetariano", "replaces" to "4"), saved)
    assertEquals(1, server.requestCount)
    assertTrue(JSONObject(request().body.readUtf8()).get("system").toString().contains("4. Come de todo"))
    // A failed save goes back to Claude, so it can say so.
    server.enqueue(sse("tool_use", text("Anotado."), call))
    server.enqueue(sse("end_turn", text("No pude guardarlo.")))
    val full = ClaudeApi.DataTool("remember", "d", remember.inputs, remember.required, true) { throw ClaudeApi.ToolProblem("full") }
    assertEquals("Anotado. No pude guardarlo.", ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "x", null, noPhoto, listOf(full), facts) {})
  }

  @Test
  fun memoryLastsAndCanBeDeleted() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val store = "test_memory"
    Memory.clear(context, store)
    val ana = Memory.save(context, "Su hermana se llama  Ana", null, store)
    Memory.save(context, "su hermana se llama ana", null, store)
    val food = Memory.save(context, "Come de todo", null, store)
    Memory.save(context, "Es vegetariano", food.id, store)
    assertEquals(listOf("Su hermana se llama Ana", "Es vegetariano"), Memory.all(context, store).map { it.text })
    assertFalse(context.getSharedPreferences("secure_store", 0).getString(store, "")!!.contains("Ana"))
    assertTrue(Memory.forget(context, ana.id, store))
    assertFalse(Memory.forget(context, 99, store))
    assertEquals(listOf(food.id), Memory.all(context, store).map { it.id })
    repeat(Memory.MAX_FACTS - 1) { Memory.save(context, "dato $it", null, store) }
    assertTrue(runCatching { Memory.save(context, "uno más", null, store) }.exceptionOrNull() is ClaudeApi.ToolProblem)
    Memory.clear(context, store)
    assertTrue(Memory.all(context, store).isEmpty())
  }

  @Test
  fun remembersTheLatestPhotos() = runBlocking {
    server.enqueue(sse("end_turn", text("Para abrir puertas.")))
    val history = listOf(
        Turn("uno", "a", byteArrayOf(9, 9, 9)),
        Turn("dos", "b", byteArrayOf(1, 2, 3)),
        Turn("tres", "c"),
        Turn("cuatro", "d", byteArrayOf(4, 5, 6)),
    )
    ClaudeApi.ask("k", "claude-haiku-5-5", history, "¿y para qué sirve?", null, noPhoto) {}
    val messages = JSONObject(request().body.readUtf8()).getJSONArray("messages")
    assertEquals(9, messages.length())
    fun content(turn: Int) = messages.getJSONObject(turn * 2).getJSONArray("content")
    fun picture(turn: Int) = content(turn).getJSONObject(0).getJSONObject("source").getString("data")
    assertEquals("text", content(0).getJSONObject(0).getString("type"))
    assertTrue(content(0).getJSONObject(1).getString("text").contains("no longer available"))
    assertEquals("AQID", picture(1))
    assertEquals("dos", content(1).getJSONObject(1).getString("text"))
    assertEquals(1, content(2).length())
    assertEquals("BAUG", picture(3))
    assertEquals(1, content(4).length())
  }

  @Test
  fun staysSilentWhenNotAddressed() = runBlocking {
    server.enqueue(sse("end_turn", text("SIL", "ENT")))
    assertEquals("", ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "pásame la sal", null, noPhoto) { error("spoke: $it") })
  }

  @Test
  fun namesTheProblem() = runBlocking {
    fun error(status: Int, type: String, message: String) =
        MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setHeader("x-should-retry", "false")
            .setBody("""{"type":"error","error":{"type":"$type","message":"$message"}}""")
    suspend fun problem(response: MockResponse): ClaudeApi.Problem? {
      server.enqueue(response)
      return try {
        ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "hola", null, noPhoto) {}
        null
      } catch (e: ClaudeApi.Failure) {
        e.problem
      }
    }
    assertEquals(ClaudeApi.Problem.KEY, problem(error(401, "authentication_error", "invalid x-api-key")))
    assertEquals(ClaudeApi.Problem.CREDIT, problem(error(400, "invalid_request_error", "Your credit balance is too low")))
    assertEquals(ClaudeApi.Problem.LIMIT, problem(error(429, "rate_limit_error", "slow down")))
    assertEquals(ClaudeApi.Problem.BUSY, problem(error(529, "overloaded_error", "Overloaded")))
    assertEquals(ClaudeApi.Problem.REFUSED, problem(sse("refusal")))
    server.shutdown()
    val offline =
        runCatching { ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "hola", null, noPhoto) {} }.exceptionOrNull()
    assertEquals(ClaudeApi.Problem.NETWORK, (offline as ClaudeApi.Failure).problem)
  }

  @Test
  fun checksTheKey() = runBlocking {
    server.enqueue(
        MockResponse().setHeader("Content-Type", "application/json")
            .setBody("""{"type":"model","id":"claude-haiku-5-5","display_name":"Claude Haiku 5.5","created_at":"2026-10-01T00:00:00Z"}"""),
    )
    ClaudeApi.check("k", "claude-haiku-5-5")
    assertTrue(request().path!!.startsWith("/v1/models/claude-haiku-5-5"))
  }

  @Test
  fun stopsAtOnceWhenInterrupted() = runBlocking {
    server.enqueue(sse("end_turn", text("tarde")).setHeadersDelay(4, TimeUnit.SECONDS))
    val asking = async { ClaudeApi.ask("k", "claude-haiku-5-5", emptyList(), "hola", null, noPhoto) {} }
    delay(1500)
    val from = System.currentTimeMillis()
    asking.cancelAndJoin()
    assertTrue(System.currentTimeMillis() - from < 1000)
  }

  @Test
  fun keepsTheKeyEncrypted() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    SecureStore.put(context, "test_key", "secreto")
    val stored = context.getSharedPreferences("secure_store", 0).getString("test_key", "")!!
    assertFalse(stored.contains("secreto"))
    assertEquals("secreto", SecureStore.get(context, "test_key"))
    SecureStore.put(context, "test_key", null)
  }
}
