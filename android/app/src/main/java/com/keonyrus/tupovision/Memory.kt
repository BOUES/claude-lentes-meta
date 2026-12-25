package com.keonyrus.tupovision

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Short facts the user told Claude about their life and things, kept between conversations. They stay on this
 * phone, encrypted, and go to Anthropic with each question. The user sees and deletes them in the app.
 */
object Memory {
  data class Fact(val id: Int, val text: String)

  const val MAX_FACTS = 60
  const val MAX_LENGTH = 300
  private const val STORE = "claude_memory"

  @Synchronized
  fun all(context: Context, store: String = STORE): List<Fact> =
      runCatching {
            val saved = JSONArray(SecureStore.get(context, store) ?: return emptyList())
            List(saved.length()) { i -> saved.getJSONObject(i).let { Fact(it.getInt("id"), it.getString("text")) } }
          }
          .getOrDefault(emptyList())

  /** Adds a fact, or puts it in the place of the one numbered [replaces]. */
  @Synchronized
  fun save(context: Context, text: String, replaces: Int? = null, store: String = STORE): Fact {
    val clean = text.replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) throw ClaudeApi.ToolProblem("There is nothing to remember.")
    if (clean.length > MAX_LENGTH) throw ClaudeApi.ToolProblem("Too long: at most $MAX_LENGTH characters.")
    val facts = all(context, store)
    val old = facts.firstOrNull { it.id == replaces }
    if (old == null) {
      facts.firstOrNull { it.text.equals(clean, ignoreCase = true) }?.let { return it }
      if (facts.size >= MAX_FACTS) {
        throw ClaudeApi.ToolProblem("Not saved: the memory is full. The user can delete some of it in the app.")
      }
    }
    val fact = Fact(old?.id ?: ((facts.maxOfOrNull { it.id } ?: 0) + 1), clean)
    write(context, if (old == null) facts + fact else facts.map { if (it.id == old.id) fact else it }, store)
    return fact
  }

  @Synchronized
  fun forget(context: Context, id: Int, store: String = STORE): Boolean {
    val facts = all(context, store)
    if (facts.none { it.id == id }) return false
    write(context, facts.filter { it.id != id }, store)
    return true
  }

  @Synchronized fun clear(context: Context, store: String = STORE) = SecureStore.put(context, store, null)

  private fun write(context: Context, facts: List<Fact>, store: String) {
    val list = JSONArray()
    facts.forEach { list.put(JSONObject().put("id", it.id).put("text", it.text)) }
    SecureStore.put(context, store, list.toString())
  }

  fun tools(context: Context) =
      listOf(
          ClaudeApi.DataTool(
              name = "remember",
              description = "Saves one lasting fact the user told you (about them, their people, pets, places or things) for all future conversations.",
              inputs =
                  mapOf(
                      "fact" to "One short sentence in the user's language, complete by itself, at most $MAX_LENGTH characters",
                      "replaces" to "Number of the remembered fact that this one corrects; leave out for a new fact",
                  ),
              required = listOf("fact"),
              quiet = true,
          ) { input ->
            save(context, input["fact"].orEmpty(), input["replaces"]?.trim()?.toIntOrNull())
            "Saved."
          },
          ClaudeApi.DataTool(
              name = "forget",
              description = "Deletes one remembered fact, when the user asks to forget it or it is no longer true.",
              inputs = mapOf("number" to "Number of the remembered fact"),
              required = listOf("number"),
              quiet = true,
          ) { input ->
            val id = input["number"]?.trim()?.toIntOrNull()
            if (id == null || !forget(context, id)) throw ClaudeApi.ToolProblem("There is no remembered fact with that number.")
            "Deleted."
          },
      )
}
