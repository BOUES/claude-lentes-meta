package com.keonyrus.tupovision

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraPhrasesTest {
  @Test
  fun looks() =
      listOf(
              "¿Qué es esto?", "Mira", "¿Qué ves?", "¿qué dice ahí?", "¿Cuánto mide esa lámpara?",
              "¿Qué hay aquí?", "tradúceme este letrero", "Toma una foto", "¿Qué tengo enfrente?",
              "¿Puedes ver el número?", "¿De qué color es esa flor?",
          )
          .forEach { assertEquals(it, true, CameraPhrases.pointsAtSomething(it)) }

  @Test
  fun doesNotLook() =
      listOf(
              "¿Cómo estás?", "¿Cuántas veces ganó México?", "nos vemos mañana", "Te veo luego",
              "¿Qué hago esta noche?", "Llego por ahí de las cinco", "¿Qué restaurantes hay aquí cerca?",
              "Eso no tiene nada que ver", "¿Cuánto es doce por ocho?", "¿Quién ganó este año?",
          )
          .forEach { assertEquals(it, false, CameraPhrases.pointsAtSomething(it)) }
}
