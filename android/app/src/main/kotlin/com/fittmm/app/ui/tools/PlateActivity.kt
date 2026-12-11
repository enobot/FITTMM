package com.fittmm.app.ui.tools

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.logic.PlateMath
import com.fittmm.app.logic.WeightUnits
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.theme.FittmmTheme
import com.fittmm.app.ui.theme.fittmm

class PlateActivity : AppCompatActivity() {
    private val vm: PlateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FittmmTheme { PlateScreen(vm) { onBackPressedDispatcher.onBackPressed() } } }
    }
}

@Composable
private fun PlateScreen(vm: PlateViewModel, onBack: () -> Unit) {
    val pounds = vm.pounds
    val unit = if (pounds) "lb" else "kg"
    fun switchUnit(toPounds: Boolean) {
        if (vm.pounds == toPounds) return
        vm.pounds = toPounds
        vm.plates.clear()
    }
    ScreenColumn {
        BackBar("Plate calculator", onBack)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UnitButton("lb", pounds, Modifier.weight(1f)) { switchUnit(true) }
            UnitButton("kg", !pounds, Modifier.weight(1f)) { switchUnit(false) }
        }
        PlateBar(vm.plates, pounds)
        if (PlateMath.overflow(vm.plates, pounds)) {
            Text(PlateMath.OVERFLOW, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
        Text("Per side: ${WeightUnits.format(PlateMath.perSide(vm.plates))} $unit",
            fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
        Text("Total: ${WeightUnits.format(PlateMath.total(vm.plates, pounds))} $unit",
            fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        Column12 {
            for (weight in if (pounds) PlateMath.POUNDS.toList() else PlateMath.KILOS.toList()) {
                PlateRow(weight, unit, PlateMath.count(vm.plates, weight),
                    onMinus = {
                        val index = vm.plates.indexOfFirst { PlateMath.same(it, weight) }
                        if (index >= 0) vm.plates.removeAt(index)
                    },
                    onPlus = {
                        vm.plates.add(weight)
                        vm.plates.sortWith { left, right -> right.compareTo(left) }
                    })
            }
        }
        OutlinedButton({ vm.plates.clear() }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Remove all") }
    }
}

@Composable
private fun Column12(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.padding(top = 12.dp)) { content() }
}

/** The selected unit is filled; the other is outlined. */
@Composable
private fun UnitButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    if (selected) Button(onClick, modifier) { Text(label) } else OutlinedButton(onClick, modifier) { Text(label) }
}

@Composable
private fun PlateRow(weight: Double, unit: String, count: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${WeightUnits.format(weight)} $unit", Modifier.width(84.dp))
        OutlinedButton(onMinus, Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("−") }
        Text(count.toString(), Modifier.width(32.dp), textAlign = TextAlign.Center)
        OutlinedButton(onPlus, Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+") }
    }
}

/** The barbell: plates on the left (heaviest nearest the bar), the bar, then the same on the right. */
@Composable
private fun PlateBar(plates: List<Double>, pounds: Boolean) {
    val shown = PlateMath.visible(plates, pounds)
    Row(
        Modifier.fillMaxWidth().height(120.dp).padding(top = 16.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (weight in shown.reversed()) Plate(weight, pounds)
        Box(Modifier.width(72.dp).height(14.dp).background(MaterialTheme.fittmm.bar, RoundedCornerShape(4.dp)))
        for (weight in shown) Plate(weight, pounds)
    }
}

@Composable
private fun Plate(weight: Double, pounds: Boolean) {
    val light = PlateMath.lightPlate(pounds, weight)
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .width(PlateMath.widthOf(pounds, weight).coerceAtLeast(16).dp)
            .height(PlateMath.heightOf(pounds, weight).dp)
            .clip(shape)
            .background(Color(PlateMath.colorOf(pounds, weight)))
            .then(if (light) Modifier.androidBorder() else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(WeightUnits.format(weight), fontSize = 9.sp, color = if (light) Color.Black else Color.White)
    }
}

private fun Modifier.androidBorder(): Modifier =
    this.then(Modifier.border(BorderStroke(1.dp, Color.Gray), RoundedCornerShape(4.dp)))
