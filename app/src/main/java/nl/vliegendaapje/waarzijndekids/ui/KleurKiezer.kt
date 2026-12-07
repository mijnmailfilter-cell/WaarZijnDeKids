package nl.vliegendaapje.waarzijndekids.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.vliegendaapje.waarzijndekids.data.Inst
import nl.vliegendaapje.waarzijndekids.data.Instellingen
import nl.vliegendaapje.waarzijndekids.data.Ouder
import nl.vliegendaapje.waarzijndekids.data.STANDAARD_KLEUR_EX
import nl.vliegendaapje.waarzijndekids.data.STANDAARD_KLEUR_IK

private val voorbeelden = listOf(
    0xFF9FB6DA, 0xFF7F9CC9, 0xFF5C7BAE, 0xFF34507F, 0xFFA7D3E8, 0xFF6FB1D6,
    0xFFF4B8CB, 0xFFF7A1B9, 0xFFE47FA0, 0xFFC2185B, 0xFFF8C8DC, 0xFFE1BEE7,
    0xFFB5E3C8, 0xFF8CCFA6, 0xFF2E7D6B, 0xFFFFE29A, 0xFFFFC27A, 0xFFF4A261,
    0xFFD7C4F2, 0xFFB39DDB, 0xFF7E57C2, 0xFFE0E0E0, 0xFFBDBDBD, 0xFF90A4AE
).map { it.toInt() }

private fun tekstOp(c: Color): Color = if (c.luminance() > 0.45f) tekstTint(c) else Color.White

@Composable
fun KleurenSectie(inst: Inst) {
    var kiezen by remember { mutableStateOf<Ouder?>(null) }
    Sectie("Kleuren van de blokken")
    Ouder.entries.forEach { o ->
        val kleur = Color(if (o == Ouder.IK) inst.kleurIk else inst.kleurEx)
        Row(
            Modifier.fillMaxWidth().clickable { kiezen = o }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(width = 96.dp, height = 28.dp).clip(RoundedCornerShape(7.dp)).background(kleur),
                contentAlignment = Alignment.Center
            ) { Text(inst.naam(o), color = tekstOp(kleur), fontWeight = FontWeight.SemiBold) }
            Text("   Tik om te wijzigen", style = MaterialTheme.typography.bodySmall)
        }
    }
    TextButton(onClick = { Instellingen.wijzig { it.copy(kleurIk = STANDAARD_KLEUR_IK, kleurEx = STANDAARD_KLEUR_EX) } }) {
        Text("Standaardkleuren terugzetten")
    }
    kiezen?.let { o ->
        KleurKiezerDialoog(
            titel = "Kleur voor ${inst.naam(o)}",
            naam = inst.naam(o),
            start = if (o == Ouder.IK) inst.kleurIk else inst.kleurEx,
            onKies = { k -> Instellingen.wijzig { if (o == Ouder.IK) it.copy(kleurIk = k) else it.copy(kleurEx = k) }; kiezen = null },
            onSluit = { kiezen = null }
        )
    }
}

@Composable
private fun KleurKiezerDialoog(titel: String, naam: String, start: Int, onKies: (Int) -> Unit, onSluit: () -> Unit) {
    var kleur by remember { mutableIntStateOf(start) }
    val hsv = remember(kleur) { FloatArray(3).also { android.graphics.Color.colorToHSV(kleur, it) } }
    fun zetHsv(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) {
        kleur = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
    }
    AlertDialog(
        onDismissRequest = onSluit,
        title = { Text(titel) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val c = Color(kleur)
                Box(
                    Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp)).background(c),
                    contentAlignment = Alignment.Center
                ) { Text(naam, color = tekstOp(c), fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(8.dp)).background(donkerTint(c)),
                    contentAlignment = Alignment.Center
                ) { Text("★ bijzondere dag", color = tekstOp(donkerTint(c))) }
                voorbeelden.chunked(6).forEach { rij ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rij.forEach { k ->
                            Box(
                                Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color(k))
                                    .then(if (k == kleur) Modifier.border(3.dp, Color.Black, RoundedCornerShape(8.dp)) else Modifier)
                                    .clickable { kleur = k }
                            )
                        }
                    }
                }
                Text("Eigen kleur", fontWeight = FontWeight.SemiBold)
                Text("Tint", style = MaterialTheme.typography.labelSmall)
                Slider(value = hsv[0], onValueChange = { zetHsv(h = it) }, valueRange = 0f..360f)
                Text("Felheid", style = MaterialTheme.typography.labelSmall)
                Slider(value = hsv[1], onValueChange = { zetHsv(s = it) }, valueRange = 0f..1f)
                Text("Helderheid", style = MaterialTheme.typography.labelSmall)
                Slider(value = hsv[2], onValueChange = { zetHsv(v = it) }, valueRange = 0f..1f)
            }
        },
        confirmButton = { TextButton(onClick = { onKies(kleur) }) { Text("Kiezen") } },
        dismissButton = { TextButton(onClick = onSluit) { Text("Annuleren") } }
    )
}
