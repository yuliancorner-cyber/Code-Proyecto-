package com.jarvis.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Separar lo que dice la IA de lo que pide hacer (la linea ACTIONS:). */
class AiActionsTest {

    @Test
    fun `the actions line is taken out of the answer`() {
        val parsed = AiActions.parse(
            "Listo, agendé subir el proceso de SAP para hoy a las 6 PM.\n" +
                "ACTIONS: [{\"type\":\"add_task\",\"title\":\"Subir el proceso de SAP\",\"date\":\"2026-12-18\",\"time\":\"18:00\"}]"
        )
        assertEquals("Listo, agendé subir el proceso de SAP para hoy a las 6 PM.", parsed.text)
        assertEquals(
            listOf(AiAction.AddTask("Subir el proceso de SAP", LocalDate.of(2026, 12, 18), 18 * 60, remind = true)),
            parsed.actions
        )
    }

    @Test
    fun `every kind of action and the ways models write them`() {
        val parsed = AiActions.parse(
            "Done!\n**ACTIONS:** ```json\n[" +
                "{\"type\":\"add_note\",\"text\":\"Libro de Cal Newport\"}," +
                "{\"type\":\"check_habit\",\"habit\":\"agua\",\"amount\":2}," +
                "{\"type\":\"complete_task\",\"title\":\"Llamar al banco\"}," +
                "{\"type\":\"add_task\",\"title\":\"Leer\",\"remind\":false}," +
                "{\"type\":\"delete_everything\"}" +
                "]\n```"
        )
        assertEquals("Done!", parsed.text)
        assertEquals(
            listOf(
                AiAction.AddNote("Libro de Cal Newport"),
                AiAction.CheckHabit("agua", 2),
                AiAction.CompleteTask("Llamar al banco"),
                AiAction.AddTask("Leer", null, null, remind = false)
            ),
            parsed.actions
        )
        // Un bloque ```json sin "ACTIONS:" tambien vale, con un objeto {"actions": [...]}.
        val fenced = AiActions.parse("Hecho.\n```json\n{\"actions\":[{\"type\":\"add_note\",\"text\":\"Idea\"}]}\n```")
        assertEquals("Hecho.", fenced.text)
        assertEquals(listOf(AiAction.AddNote("Idea")), fenced.actions)
    }

    @Test
    fun `bad or missing actions do nothing`() {
        assertEquals(AiActions.Parsed("Just an answer.", emptyList()), AiActions.parse("Just an answer."))
        assertEquals(emptyList<AiAction>(), AiActions.parse("Ok\nACTIONS: [{\"type\":\"add_task\",\"title\":").actions)
        assertEquals(emptyList<AiAction>(), AiActions.parse("Ok\nACTIONS: []").actions)
        // Fecha u hora imposibles: la tarea se crea sin ellas.
        val odd = AiActions.parse("Ok\nACTIONS: [{\"type\":\"add_task\",\"title\":\"X\",\"date\":\"mañana\",\"time\":\"25:00\"}]")
        assertEquals(listOf(AiAction.AddTask("X", null, null, remind = false)), odd.actions)
        // Como mucho 5 acciones por respuesta.
        val many = (1..9).joinToString(",") { "{\"type\":\"add_note\",\"text\":\"n$it\"}" }
        assertEquals(AiActions.MAX_ACTIONS, AiActions.parse("Ok\nACTIONS: [$many]").actions.size)
        // Una respuesta que solo trae acciones queda sin texto (JARVIS confirma por su cuenta).
        assertTrue(AiActions.parse("ACTIONS: [{\"type\":\"add_note\",\"text\":\"x\"}]").text.isEmpty())
    }

    @Test
    fun `calendar events`() {
        val parsed = AiActions.parse(
            "Listo, agendé la cita.\nACTIONS: [" +
                "{\"type\":\"add_event\",\"title\":\"Cita con el médico\",\"date\":\"2026-12-24\",\"time\":\"15:00\",\"minutes\":30,\"location\":\"Clínica del Country\"}," +
                "{\"type\":\"calendar_event\",\"title\":\"Viaje a Cartagena\",\"date\":\"2026-12-28\"}," +
                "{\"type\":\"event\",\"name\":\"Reunión\",\"time\":\"9:30\",\"duration\":2000}," +
                "{\"type\":\"add_event\"}" +
                "]"
        )
        assertEquals("Listo, agendé la cita.", parsed.text)
        assertEquals(
            listOf(
                AiAction.AddEvent("Cita con el médico", LocalDate.of(2026, 12, 24), 15 * 60, 30, "Clínica del Country"),
                AiAction.AddEvent("Viaje a Cartagena", LocalDate.of(2026, 12, 28), null, null, ""),
                // Una duracion absurda se ignora (queda la de por defecto).
                AiAction.AddEvent("Reunión", null, 9 * 60 + 30, null, "")
            ),
            parsed.actions
        )
    }
}
