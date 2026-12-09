// Frases motivacionais da verificação do meio da atividade: a voz fala uma, a pessoa repete. Curtas, mas
// não tanto quanto "I want to be rich"; sem contrações ("I am", não "I'm"), pro reconhecedor conferir
// melhor. Pra mudar, é só mexer na lista: todo dia o app sorteia dela quantas o dono pediu (frasesDoDia; de começo, 5).
package com.implacavel.alarme

import java.time.LocalDate
import kotlin.random.Random

val FRASES_MOTIVACIONAIS = listOf(
    "I am fully awake and ready to make money",
    "Today I choose discipline over comfort",
    "My mind is clear and my body is ready",
    "I get up early because my goals matter",
    "Every morning I become a better version of myself",
    "I am focused, full of energy and unstoppable today",
    "Hard work today builds my freedom tomorrow",
    "I wake up with purpose and gratitude",
    "I am the boss of my time and my day",
    "Success starts the moment I leave my bed",
    "I am awake, alert and full of energy",
    "My future self is thanking me right now",
    "I keep my promises, starting with this alarm",
    "Today I will do the work that others avoid",
    "I am strong, healthy and ready to win",
    "Money comes to people who show up early",
    "I turn every morning into my advantage",
    "I do not wait for motivation, I create it",
    "Small wins every morning build a great life",
    "I am grateful for this brand new day",
    "My energy is high and my focus is sharp",
    "I am building the life I want one day at a time",
    "Discipline is my superpower every single morning",
    "Nothing can stop me when I am fully awake",
    "I am ready to make today really count",
    "I rise early and I rise strong",
    "I take action now and not tomorrow",
    "Great things happen when I get out of bed",
    "I control my mornings so I control my life",
    "I am wide awake and ready for real work",
    "Every sunrise is a new chance to win",
    "I show up and I finish what I start",
    "My habits shape my future and I choose them well",
    "I trade a few minutes of sleep for a better life",
    "I am calm, confident and in control of my day",
    "The early hours belong to those who want more",
    "I do the hard thing first and the day gets easy",
    "I move with purpose from the very first minute",
)

/**
 * As [quantas] frases do [dia] ([Tempos.frases]): sempre as mesmas no mesmo dia, outras no dia seguinte.
 * Passou do tamanho da base, recomeça embaralhando de novo, sem a mesma frase duas vezes seguidas na emenda.
 */
fun frasesDoDia(dia: LocalDate, quantas: Int): List<String> {
    val sorteio = Random(dia.toEpochDay())
    val lista = mutableListOf<String>()
    while (lista.size < quantas) {
        val volta = FRASES_MOTIVACIONAIS.shuffled(sorteio)
        lista += if (volta.first() == lista.lastOrNull()) volta.drop(1) + volta.first() else volta
    }
    return lista.take(quantas.coerceAtLeast(0))
}
