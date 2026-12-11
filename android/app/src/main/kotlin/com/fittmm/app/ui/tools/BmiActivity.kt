package com.fittmm.app.ui.tools

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.logic.BmiCalculator
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.theme.FittmmTheme

class BmiActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FittmmTheme {
                var weight by rememberSaveable { mutableStateOf("") }
                var height by rememberSaveable { mutableStateOf("") }
                var result by rememberSaveable { mutableStateOf("") }
                val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                ScreenColumn {
                    BackBar("BMI") { onBackPressedDispatcher.onBackPressed() }
                    Text("Weight in kilograms and height in meters.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(weight, { weight = it }, label = { Text("Weight (kg)") }, singleLine = true,
                        keyboardOptions = decimal, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                    OutlinedTextField(height, { height = it }, label = { Text("Height (meters)") }, singleLine = true,
                        keyboardOptions = decimal, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    Button({ result = calculate(weight, height) }, Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        Text("Calculate")
                    }
                    Text(result, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                }
            }
        }
    }

    private fun calculate(weightText: String, heightText: String): String {
        val weight = weightText.trim().toDoubleOrNull()
        val height = heightText.trim().toDoubleOrNull()
        if (weight == null || height == null) return "Enter weight in kilograms and height in meters."
        return try {
            val bmi = BmiCalculator.calculate(weight, height)
            "Your BMI: $bmi\n${BmiCalculator.category(bmi)}"
        } catch (error: IllegalArgumentException) {
            error.message.orEmpty()
        }
    }
}
