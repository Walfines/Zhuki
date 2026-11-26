package com.example.Zhuki

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GoldRepository {
    private val api = CbrApi.create()

    suspend fun fetchAndSaveGoldPrice(context: Context): Double? = withContext(Dispatchers.IO) {
        var price: Double? = null
        try {
            val format = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            val today = format.format(Date())
            val response = api.getGoldPrice(today, today)

            val goldRecord = response.records?.find { it.code == "1" }
            price = goldRecord?.buy?.replace(",", ".")?.toDoubleOrNull()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (price != null) {
            val prefs = context.getSharedPreferences("gold_prefs", Context.MODE_PRIVATE)
            prefs.edit().putFloat("gold_price", price.toFloat()).apply()
        }

        price
    }

    fun getSavedPrice(context: Context): Float {
        val prefs = context.getSharedPreferences("gold_prefs", Context.MODE_PRIVATE)
        return prefs.getFloat("gold_price", 0f)
    }
}