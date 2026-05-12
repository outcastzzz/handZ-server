package ru.handz.config

object Categories {
    val all = listOf("Украшения", "Одежда", "Декор", "Игрушки", "Посуда", "Сумки", "Другое")
    fun isValid(c: String) = c in all
}