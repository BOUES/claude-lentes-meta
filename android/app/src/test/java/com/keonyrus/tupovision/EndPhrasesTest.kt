package com.keonyrus.tupovision

import org.junit.Assert.assertEquals
import org.junit.Test

class EndPhrasesTest {
  @Test
  fun ends() =
      listOf(
              "Adiós, Claude", "adiós", "Termina la conversación", "Eso es todo", "Eso es todo, gracias",
              "Ok, eso es todo por hoy", "Muchas gracias Claude, eso es todo", "Chao Cloud", "Para ya", "Claude, para",
              "Ya no escuches", "Hasta mañana", "Nada más, gracias", "Termina la conversación por favor",
          )
          .forEach { assertEquals(it, true, EndPhrases.endsConversation(it)) }

  @Test
  fun goesOn() =
      listOf(
              "¿Cómo se dice adiós en francés?", "Para", "¿Para qué sirve?", "Gracias", "Ok", "Claude", "",
              "¿Eso es todo lo que tengo mañana?", "¿A qué hora termina la película?", "Nos vemos con Ana el viernes",
              "¿Cuándo termina?", "Dile adiós a mi hermano", "¿Y nada más tengo eso?", "Bueno, ya",
          )
          .forEach { assertEquals(it, false, EndPhrases.endsConversation(it)) }
}
