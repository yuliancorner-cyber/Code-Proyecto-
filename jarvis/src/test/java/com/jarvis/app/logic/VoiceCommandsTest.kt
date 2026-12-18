package com.jarvis.app.logic

import com.jarvis.app.data.Habit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Ordenes de voz en espanol e ingles, y fechas/horas dentro de ellas. */
class VoiceCommandsTest {

    // Miercoles 16 de diciembre de 2026, 10:00 AM.
    private val now = LocalDateTime.of(2026, 12, 16, 10, 0)
    private val today: LocalDate = now.toLocalDate()

    private fun parse(text: String) = VoiceCommands.parse(text, now)
    private fun date(text: String) = DateParser.parse(text, now)

    // ------------------------------------------------------------ Tareas

    @Test
    fun `the example from the user`() {
        assertEquals(
            Command.AddTask("Buscar información acerca de tal tema", null, null, remind = false),
            parse("Oye Jarvis, agrega a tareas el buscar información acerca de tal tema")
        )
    }

    @Test
    fun `spanish task phrasings`() {
        val expected = Command.AddTask("Comprar pan", null, null, remind = false)
        for (phrase in listOf(
            "agrega a tareas comprar pan",
            "añade a mis tareas comprar pan",
            "agrega una tarea comprar pan",
            "Añade una nueva tarea: comprar pan",
            "crea una tarea para comprar pan",
            "nueva tarea comprar pan",
            "jarvis, tengo que comprar pan",
            "hey jarvis pon en tareas comprar pan por favor"
        )) {
            assertEquals(phrase, expected, parse(phrase))
        }
    }

    @Test
    fun `asking JARVIS to schedule something in natural spanish`() {
        // La frase tal cual la dicto el celular (con "necesito" repetido).
        assertEquals(
            Command.AddTask("Subir el proceso de SAP", today, 18 * 60, remind = true),
            parse("necesito Necesito que me agendas una tarea necesito subir el proceso de SAP hoy a las 6 de la tarde")
        )
        for (phrase in listOf(
            "necesito que me agendes comprar pan",
            "puedes agendarme comprar pan",
            "quiero crear una tarea para comprar pan",
            "agéndame comprar pan",
            "agenda una tarea de comprar pan"
        )) {
            assertEquals(phrase, Command.AddTask("Comprar pan", null, null, remind = false), parse(phrase))
        }
        assertEquals(
            Command.AddTask("Llamar a mamá", null, null, remind = true),
            parse("necesito que me recuerdes llamar a mamá")
        )
        // Esto no son tareas: las resuelve la IA.
        for (phrase in listOf("quiero programar en Kotlin", "necesito ayuda con mi tesis", "programa de televisión favorito")) {
            assertTrue(phrase, parse(phrase) is Command.Unknown)
        }
    }

    @Test
    fun `finding a task by its name`() {
        val tasks = listOf(
            com.jarvis.app.data.Task(id = 1, title = "Llamar al banco", dueDate = today.plusDays(3).toEpochDay()),
            com.jarvis.app.data.Task(id = 2, title = "Llamar al banco", dueDate = today.toEpochDay()),
            com.jarvis.app.data.Task(id = 3, title = "Estudiar cálculo", done = true),
            com.jarvis.app.data.Task(id = 4, title = "Renovar la cédula")
        )
        assertEquals(2L, VoiceCommands.matchTask("llamar al banco", tasks, today)?.id) // la que vence antes
        assertEquals(4L, VoiceCommands.matchTask("la cedula", tasks, today)?.id)
        assertNull(VoiceCommands.matchTask("estudiar calculo", tasks, today)) // ya hecha
        assertNull(VoiceCommands.matchTask("pasear al perro", tasks, today))
    }

    @Test
    fun `english task phrasings`() {
        val expected = Command.AddTask("Buy bread", null, null, remind = false)
        for (phrase in listOf(
            "add a task to buy bread",
            "Hey Jarvis, add task buy bread",
            "add to my tasks buy bread",
            "create a new task: buy bread",
            "I need to buy bread",
            "todo buy bread please"
        )) {
            assertEquals(phrase, expected, parse(phrase))
        }
    }

    @Test
    fun `task with date and time sets a reminder`() {
        assertEquals(
            Command.AddTask("Llamar al banco", today.plusDays(1), 15 * 60, remind = true),
            parse("agrega a tareas llamar al banco mañana a las 3")
        )
        assertEquals(
            Command.AddTask("Call mom", today.plusDays(1), 18 * 60 + 30, remind = true),
            parse("add a task to call mom tomorrow at 6:30 pm")
        )
    }

    @Test
    fun `remind me always reminds`() {
        assertEquals(
            Command.AddTask("Pagar el arriendo", today.plusDays(2), null, remind = true),
            parse("recuérdame pagar el arriendo pasado mañana")
        )
        assertEquals(
            Command.AddTask("Take the pills", today, 21 * 60, remind = true),
            parse("remind me to take the pills at 9 pm")
        )
    }

    // ------------------------------------------------------------- Notas

    @Test
    fun `notes go to the inbox`() {
        assertEquals(Command.AddNote("El libro de Cal Newport es muy bueno"), parse("anota que el libro de Cal Newport es muy bueno"))
        assertEquals(Command.AddNote("Probar la app de meditación"), parse("Jarvis, guarda una nota: probar la app de meditación"))
        assertEquals(Command.AddNote("Idea for the thesis title"), parse("take a note idea for the thesis title"))
        assertEquals(Command.AddNote("Rest days matter"), parse("note that rest days matter"))
    }

    @Test
    fun `anota tarea is a task, not a note`() {
        assertTrue(parse("anota una tarea revisar el correo") is Command.AddTask)
    }

    // ----------------------------------------------------------- Habitos

    @Test
    fun `checking habits`() {
        assertEquals(Command.CheckHabit("lectura", null), parse("marca lectura"))
        assertEquals(Command.CheckHabit("lectura", null), parse("marca el hábito de lectura como hecho"))
        assertEquals(Command.CheckHabit("reading", null), parse("mark reading as done"))
        assertEquals(Command.CheckHabit("diary", null), parse("I did my diary"))
        assertEquals(Command.CheckHabit("water", 1), parse("tomé un vaso de agua"))
        assertEquals(Command.CheckHabit("water", 2), parse("Jarvis, bebí dos vasos de agua"))
        assertEquals(Command.CheckHabit("water", 1), parse("I drank a glass of water"))
    }

    @Test
    fun `habit names match in spanish and english`() {
        val habits = listOf(
            Habit(id = 1, name = "Reading"), Habit(id = 2, name = "Go to Sleep early"), Habit(id = 3, name = "Diary"),
            Habit(id = 4, name = "Water", target = 8), Habit(id = 5, name = "Skincare"), Habit(id = 6, name = "Clean my Room"),
            Habit(id = 7, name = "Good Diet"), Habit(id = 8, name = "Night gratitude"), Habit(id = 9, name = "Social Media Limit"),
            Habit(id = 10, name = "Old", archived = true)
        )
        fun match(q: String) = VoiceCommands.matchHabit(q, habits)?.name
        assertEquals("Reading", match("lectura"))
        assertEquals("Reading", match("leer"))
        assertEquals("Reading", match("reading"))
        assertEquals("Water", match("agua"))
        assertEquals("Diary", match("mi diario"))
        assertEquals("Go to Sleep early", match("dormir temprano"))
        assertEquals("Clean my Room", match("limpiar el cuarto"))
        assertEquals("Night gratitude", match("gratitud"))
        assertEquals("Social Media Limit", match("redes sociales"))
        assertEquals("Good Diet", match("dieta"))
        assertNull(match("old"))
        assertNull(match("astronomía"))
        assertNull(match(""))
    }

    // --------------------------------------------------- Preguntas y resto

    @Test
    fun `questions`() {
        for (q in listOf("¿qué tengo hoy?", "Jarvis, qué tengo para hoy", "cómo está mi día", "what's my day", "what do I have today")) {
            assertEquals(q, Command.TodaySummary, parse(q))
        }
        for (q in listOf("¿cómo voy con mis hábitos?", "qué hábitos me faltan", "how am I doing with my habits")) {
            assertEquals(q, Command.HabitsStatus, parse(q))
        }
    }

    @Test
    fun `anything else is unknown`() {
        assertEquals(Command.Unknown("¿Cuál es la capital de Francia?"), parse("Jarvis, ¿Cuál es la capital de Francia?"))
        assertEquals(Command.Unknown("hola"), parse("hola"))
        assertTrue(parse("agrega a tareas mañana") is Command.Unknown)
    }

    @Test
    fun `titles are cleaned`() {
        assertEquals("Buscar algo", VoiceCommands.cleanTitle("  el buscar algo. "))
        assertEquals("Read the book", VoiceCommands.cleanTitle("to read the book"))
        assertEquals("", VoiceCommands.cleanTitle(" , "))
    }

    // ------------------------------------------------------ Fechas y horas

    @Test
    fun `spanish days`() {
        assertEquals(today, date("hacer la compra hoy").date)
        assertEquals(today.plusDays(1), date("hacer la compra mañana").date)
        assertEquals(today.plusDays(2), date("hacer la compra pasado mañana").date)
        assertEquals(today.plusDays(2), date("el viernes").date) // miercoles -> viernes
        assertEquals(today.plusDays(7), date("el miércoles").date) // mismo dia -> la semana que viene
        assertEquals(today.plusDays(5), date("el próximo lunes").date)
        assertEquals(today.plusDays(3), date("en tres días").date)
        assertEquals(today.plusDays(14), date("en 2 semanas").date)
        assertEquals(LocalDate.of(2027, 1, 5), date("el 5 de enero").date)
        assertEquals(LocalDate.of(2026, 12, 24), date("el 24 de diciembre").date)
    }

    @Test
    fun `english days`() {
        assertEquals(today.plusDays(1), date("tomorrow").date)
        assertEquals(today.plusDays(2), date("the day after tomorrow").date)
        assertEquals(today.plusDays(5), date("on monday").date)
        assertEquals(today.plusDays(1), date("in a day").date)
        assertEquals(LocalDate.of(2027, 3, 3), date("on March 3rd").date)
    }

    @Test
    fun `spanish times`() {
        assertEquals(15 * 60, date("a las 3").minutes)
        assertEquals(9 * 60, date("a las 9").minutes)
        assertEquals(9 * 60, date("a las 9 de la mañana").minutes)
        assertEquals(15 * 60 + 30, date("a las 3 y media").minutes)
        assertEquals(19 * 60 + 15, date("a las 7 y cuarto de la noche").minutes)
        assertEquals(13 * 60, date("a la una de la tarde").minutes)
        assertEquals(20 * 60 + 45, date("a las 20:45").minutes)
        assertEquals(15 * 60, date("a las 3 p. m.").minutes)
        assertEquals(12 * 60, date("al mediodía").minutes)
        assertEquals(0, date("a las 12 de la noche").minutes)
    }

    @Test
    fun `english times`() {
        assertEquals(15 * 60, date("at 3").minutes)
        assertEquals(8 * 60, date("at 8 am").minutes)
        assertEquals(18 * 60 + 30, date("at 6:30 pm").minutes)
        assertEquals(12 * 60, date("at noon").minutes)
        assertEquals(21 * 60, date("9 pm").minutes)
        assertEquals(14 * 60 + 5, date("14:05").minutes)
        assertEquals(20 * 60, date("at 8 in the evening").minutes)
    }

    @Test
    fun `a time without a day is today if still ahead, otherwise tomorrow`() {
        assertEquals(today, date("a las 3").date) // 15:00 > 10:00
        assertEquals(today.plusDays(1), date("a las 8 de la mañana").date) // 8:00 < 10:00
        assertEquals(today, date("esta noche").date)
        assertEquals(20 * 60, date("esta noche").minutes)
    }

    @Test
    fun `the morning is not tomorrow`() {
        val r = date("hacer ejercicio por la mañana")
        assertNull(r.date)
        assertEquals("hacer ejercicio por la mañana", r.text)
    }

    @Test
    fun `date words are removed from the text`() {
        assertEquals("llamar al banco", date("llamar al banco mañana a las 3").text)
        assertEquals("call mom", date("call mom tomorrow at 6:30 pm").text)
        assertEquals("comprar regalos", date("comprar regalos para el 24 de diciembre").text)
        assertEquals("sin fecha", date("sin fecha").text)
        assertNull(date("sin fecha").date)
    }
}
