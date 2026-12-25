package com.keonyrus.tupovision

import java.text.Normalizer

/**
 * Spanish phrases that end the conversation by voice. The whole utterance has to be one, give or
 * take a name and a courtesy: "¿cómo se dice adiós en francés?" is a question like any other.
 */
object EndPhrases {
  // Recognition does not always know the name.
  private val NAMES = setOf("claude", "claud", "clod", "cloud", "clau", "claudio", "claudia", "clot")
  private val COURTESIES =
      setOf("ok", "okay", "okey", "bueno", "bien", "vale", "listo", "ya", "gracias", "muchas", "muchisimas", "por", "favor", "pues", "oye", "entonces", "perfecto")
  private val ENDINGS =
      setOf(
          "adios", "chao", "chau", "bye", "hasta luego", "hasta pronto", "hasta manana", "nos vemos",
          "eso es todo", "es todo", "eso seria todo", "seria todo", "eso era todo", "nada mas", "eso es todo por hoy",
          "eso es todo por ahora", "termina", "terminar", "termina la conversacion", "terminar conversacion",
          "terminar la conversacion", "terminamos", "finaliza la conversacion", "cierra la conversacion",
          "cerrar conversacion", "corta la conversacion", "para la conversacion", "deten la conversacion",
          "acaba la conversacion", "apagate", "detente", "deja de escuchar", "deja de escucharme", "ya no escuches",
      )

  fun endsConversation(text: String): Boolean {
    val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    val words = plain.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    val said = words.filter { it !in NAMES }
    if (said.joinToString(" ") in ENDINGS) return true
    // Courtesies only around the phrase, so that nothing is lost from inside it ("por hoy").
    val core = said.dropWhile { it in COURTESIES }.dropLastWhile { it in COURTESIES }
    if (core.joinToString(" ") in ENDINGS) return true
    // "Para" alone is more often the start of a question.
    return core == listOf("para") && words.any { it in NAMES || it == "ya" }
  }
}
