package com.example.forcavendas

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object OrderMobileIdGenerator {
    private val formatter = SimpleDateFormat("yyddMMHHmm", Locale.US)

    @Synchronized
    fun format(date: Date): Long =
        formatter.format(date).toLong()
}
