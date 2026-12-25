package com.keonyrus.tupovision

/**
 * Spanish phrases that mean "look at what is in front of me", so the photo is taken before asking
 * and the answer comes sooner. Whatever is missed here is no loss: Claude can still ask for the
 * camera itself. A false match costs a photo, so words are compared whole and with their accents
 * ("estás" is not "estas").
 *
 * The idea and much of the word list come from ClaudeVision (MIT), see THIRD_PARTY.md.
 */
object CameraPhrases {
  private val POINTING =
      setOf(
          "esto", "éste", "ésta", "mira", "mire", "míralo", "mírala", "míralos", "míralas", "mirando",
          "ves", "veo", "viendo", "fíjate", "fijate", "checa", "observa", "enfrente",
      )
  private val PLACES = setOf("ahí", "ahi", "aquí", "aqui", "acá", "aca", "allá", "allí")
  private val POINTERS =
      setOf("este", "esta", "estos", "estas", "ese", "esa", "esos", "esas", "aquel", "aquella")
  private val THINGS =
      setOf(
          "lámpara", "lampara", "luz", "luces", "foco", "focos", "cosa", "cosas", "aparato", "bocina",
          "tele", "televisión", "contacto", "enchufe", "apagador", "cuarto", "edificio", "casa",
          "tienda", "letrero", "cartel", "señal", "anuncio", "menú", "menu", "etiqueta", "producto",
          "planta", "flor", "árbol", "perro", "gato", "animal", "pájaro", "insecto", "coche", "carro",
          "moto", "camión", "calle", "puerta", "botón", "pantalla", "libro", "página", "texto",
          "papel", "documento", "recibo", "plato", "comida", "fruta", "botella", "medicina",
          "monumento", "estatua", "cuadro", "ropa", "camisa", "zapatos", "tenis", "color", "objeto",
      )
  // "Por ahí de las cinco", "hasta aquí", "de aquí a mañana" do not point at anything.
  private val BEFORE_PLACE = setOf("por", "hasta", "desde", "de")
  private val PHRASES =
      listOf(
          "qué ves", "que ves", "puedes ver", "alcanzas a ver", "toma una foto", "toma foto", "tómale una foto",
          "tómale foto", "saca una foto", "haz una foto", "usa la cámara", "prende la cámara",
          "enciende la cámara", "abre la cámara", "delante de mí", "frente a mí", "qué dice ahí",
      )

  fun pointsAtSomething(question: String): Boolean {
    val words = question.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    val line = " " + words.joinToString(" ") + " "
    if (PHRASES.any { line.contains(" $it ") }) return true
    return words.withIndex().any { (i, word) ->
      val before = words.getOrNull(i - 1)
      val after = words.getOrNull(i + 1)
      when {
        word == "veo" || word == "ves" -> before != "nos" && before != "te" // "nos vemos", "te veo luego"
        word in POINTING -> true
        word in PLACES -> before !in BEFORE_PLACE && after != "cerca"
        word in POINTERS -> after in THINGS
        else -> false
      }
    }
  }
}
