package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.RankTier
import com.example.model.RankingProfile
import com.example.model.UiState
import com.example.model.rankTierForPoints
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BioEmerald
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalSlate

@Composable
fun RankingsScreen(
    currentUserId: String,
    myRankingState: UiState<RankingProfile?>,
    leaderboardState: UiState<List<RankingProfile>>,
    onUpdateCallsign: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingCallsign by remember { mutableStateOf(false) }

    val myProfile = (myRankingState as? UiState.Success)?.data

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val rp = myProfile?.rankPoints ?: 100L
            val tier = rankTierForPoints(rp)
            val nextTier = RankTier.entries.firstOrNull { it.minRp > tier.minRp }
            val progress = if (nextTier != null) {
                ((rp - tier.minRp).toFloat() / (nextTier.minRp - tier.minRp).toFloat()).coerceIn(0f, 1f)
            } else 1f

            Card(
                colors = CardDefaults.cardColors(containerColor = GunmetalSurface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmberAccent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(AmberAccent.copy(alpha = 0.16f))
                                    .border(2.dp, AmberAccent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(tier.badgeLabel, style = MaterialTheme.typography.titleLarge, color = AmberAccent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        myProfile?.callsign ?: "Operator",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    IconButton(onClick = { editingCallsign = true }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Callsign", tint = TacticalCyan, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(
                                    "${tier.title.uppercase()} • $rp RP",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberAccent
                                )
                            }
                        }
                        Icon(Icons.Default.MilitaryTech, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(30.dp))
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        color = AmberAccent,
                        trackColor = TacticalSlate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    if (nextTier != null) {
                        Text(
                            "${nextTier.minRp - rp} RP to ${nextTier.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatBadge("KILLS", "${myProfile?.kills ?: 0}")
                        StatBadge("HEADSHOTS", "${myProfile?.headshots ?: 0}")
                        StatBadge("BEST WAVE", "${myProfile?.bestWave ?: 0}")
                        StatBadge("WINS", "${myProfile?.wins ?: 0}")
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = AmberAccent)
                Text("GLOBAL SECTOR RANKINGS", style = MaterialTheme.typography.titleLarge)
            }
        }

        when (leaderboardState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(leaderboardState.message, color = CrimsonPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            is UiState.Success -> {
                val players = leaderboardState.data
                if (players.isEmpty()) {
                    item {
                        Text("Complete a match in City Center to post your first rank score!", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    itemsIndexed(players, key = { _, p -> p.userId }) { index, player ->
                        val isMe = player.userId == currentUserId
                        val tier = rankTierForPoints(player.rankPoints)
                        Surface(
                            color = if (isMe) TacticalSlate else GunmetalSurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (isMe) TacticalCyan else SteelBorder, RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "#${index + 1}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (index < 3) AmberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(36.dp)
                                    )
                                    Column {
                                        Text(
                                            player.callsign + if (isMe) " (YOU)" else "",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "${tier.title} • ${player.kills} Kills • Wave ${player.bestWave}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    "${player.rankPoints} RP",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = BioEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingCallsign) {
        var draftName by remember { mutableStateOf(myProfile?.callsign ?: "Operator") }
        AlertDialog(
            onDismissRequest = { editingCallsign = false },
            title = { Text("UPDATE CALLSIGN") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it.take(24) },
                    label = { Text("Combat Callsign (2-24 chars)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingCallsign = false
                        onUpdateCallsign(draftName)
                    },
                    enabled = draftName.trim().length >= 2
                ) { Text("SAVE") }
            },
            dismissButton = {
                TextButton(onClick = { editingCallsign = false }) { Text("CANCEL") }
            }
        )
    }
}

@Composable
private fun StatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
