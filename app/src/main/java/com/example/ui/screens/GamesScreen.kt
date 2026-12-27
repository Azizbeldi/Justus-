package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CoupleFunData
import com.example.data.CoupleGameSession
import com.example.data.CoupleSpace
import com.example.data.GameStatus
import com.example.data.GameType
import com.example.data.LocalPrefs
import com.example.ui.components.RomanticGlowBackground

@Composable
fun GamesScreen(
    currentUserId: String,
    couple: CoupleSpace?,
    partnerDisplayName: String,
    localPrefs: LocalPrefs,
    games: List<CoupleGameSession>,
    onTicTacToeMove: (cellIndex: Int) -> Unit,
    onResetTicTacToe: () -> Unit,
    onSubmitWyrPick: (option: String) -> Unit,
    onNextWyrRound: () -> Unit,
    onSubmitQuizPick: (option: String) -> Unit,
    onNextQuizRound: () -> Unit,
    onSendTruthOrDareToChat: (type: String, prompt: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val tttGame = games.firstOrNull { it.gameType == GameType.TIC_TAC_TOE.name }
    val wyrGame = games.firstOrNull { it.gameType == GameType.WOULD_YOU_RATHER.name }
    val quizGame = games.firstOrNull { it.gameType == GameType.QUIZ.name }

    var todIndex by remember { mutableIntStateOf(0) }
    val todItem = CoupleFunData.TruthOrDareList[todIndex % CoupleFunData.TruthOrDareList.size]

    RomanticGlowBackground(
        pattern = localPrefs.chatBackgroundPattern,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("games_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                "Couple Games Arcade",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Play live together inside JustUs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (couple == null || couple.memberUids.size < 2) {
                    item {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                        ) {
                            Text(
                                text = "Pair with your partner on the Us tab to play live turns together — you can still try the Truth or Dare spinner below!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    // 1. Heart Tic-Tac-Toe
                    item {
                        HeartTicTacToeCard(
                            game = tttGame,
                            currentUserId = currentUserId,
                            partnerName = partnerDisplayName,
                            onMove = onTicTacToeMove,
                            onReset = onResetTicTacToe
                        )
                    }

                    // 2. Would You Rather — Match Edition
                    item {
                        WouldYouRatherCard(
                            game = wyrGame,
                            currentUserId = currentUserId,
                            partnerName = partnerDisplayName,
                            onPick = onSubmitWyrPick,
                            onNextRound = onNextWyrRound
                        )
                    }

                    // 3. Couple Quiz
                    item {
                        CoupleQuizCard(
                            game = quizGame,
                            currentUserId = currentUserId,
                            partnerName = partnerDisplayName,
                            onPick = onSubmitQuizPick,
                            onNextRound = onNextQuizRound
                        )
                    }
                }

                // 4. Love Truth or Dare Spinner
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("tod_card"),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🎲 Love Truth or Dare",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Surface(
                                    shape = RoundedCornerShape(50.dp),
                                    color = if (todItem.type == "Truth") MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = todItem.type.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (todItem.type == "Truth") MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = todItem.prompt,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        todIndex = (todIndex + 1 + (0..3).random()) % CoupleFunData.TruthOrDareList.size
                                    },
                                    modifier = Modifier.weight(1f).testTag("tod_spin_button")
                                ) {
                                    Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Spin")
                                }
                                if (couple != null) {
                                    Button(
                                        onClick = { onSendTruthOrDareToChat(todItem.type, todItem.prompt) },
                                        modifier = Modifier.weight(1f).testTag("tod_send_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Send to Chat")
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun HeartTicTacToeCard(
    game: CoupleGameSession?,
    currentUserId: String,
    partnerName: String,
    onMove: (Int) -> Unit,
    onReset: () -> Unit
) {
    val board = (game?.boardState ?: "_________").padEnd(9, '_').take(9)
    val amCreator = game == null || game.creatorUid == currentUserId
    val myWins = if (amCreator) (game?.creatorWins ?: 0L) else (game?.partnerWins ?: 0L)
    val partnerWins = if (amCreator) (game?.partnerWins ?: 0L) else (game?.creatorWins ?: 0L)
    val isFinished = game?.parsedStatus == GameStatus.FINISHED
    val isMyTurn = game == null || (!isFinished && game.turnUid == currentUserId)

    val statusText = when {
        game == null -> "Tap any square to start · You are ❤️"
        isFinished && game.winnerUid == "DRAW" -> "It's a sweet tie! Tap rematch."
        isFinished && game.winnerUid == currentUserId -> "You won this round! 🎉"
        isFinished -> "$partnerName won this round! 👑"
        isMyTurn -> "Your turn (${if (amCreator) "❤️" else "✨"})"
        else -> "Waiting for $partnerName…"
    }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("ttt_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("❤️ Heart Tic-Tac-Toe", style = MaterialTheme.typography.titleMedium)
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "You $myWins – $partnerWins",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 290.dp).align(Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (r in 0..2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (c in 0..2) {
                            val idx = r * 3 + c
                            val ch = board[idx]
                            val canTap = ch == '_' && isMyTurn && !isFinished
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(
                                        1.dp,
                                        if (canTap) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .clickable(enabled = canTap) { onMove(idx) }
                                    .testTag("ttt_cell_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (ch) {
                                        'X' -> "❤️"
                                        'O' -> "✨"
                                        else -> ""
                                    },
                                    fontSize = 32.sp
                                )
                            }
                        }
                    }
                }
            }

            if (isFinished || (game != null && board != "_________")) {
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.fillMaxWidth().testTag("ttt_reset_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFinished) "Play rematch" else "Restart board")
                }
            }
        }
    }
}

@Composable
private fun WouldYouRatherCard(
    game: CoupleGameSession?,
    currentUserId: String,
    partnerName: String,
    onPick: (String) -> Unit,
    onNextRound: () -> Unit
) {
    val idx = ((game?.promptIndex ?: 0L).toInt()) % CoupleFunData.WouldYouRatherList.size
    val item = CoupleFunData.WouldYouRatherList[idx]
    val amCreator = game == null || game.creatorUid == currentUserId
    val myPick = if (amCreator) game?.pickCreator else game?.pickPartner
    val partnerPick = if (amCreator) game?.pickPartner else game?.pickCreator
    val bothPicked = !myPick.isNullOrBlank() && !partnerPick.isNullOrBlank()
    val matched = bothPicked && myPick == partnerPick

    Card(
        modifier = Modifier.fillMaxWidth().testTag("wyr_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🤔 Would You Rather", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Round ${game?.round ?: 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(item.question, style = MaterialTheme.typography.bodyLarge)

            listOf(item.optionA, item.optionB).forEach { opt ->
                val selected = myPick == opt
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !bothPicked) { onPick(opt) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(opt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        if (selected) {
                            Text("You", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        }
                        if (bothPicked && partnerPick == opt) {
                            Spacer(Modifier.width(6.dp))
                            Text(partnerName, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }

            if (bothPicked) {
                Text(
                    text = if (matched) "💖 Perfect match! You picked the same!" else "Cute contrast! Now discuss why 😄",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = onNextRound,
                    modifier = Modifier.fillMaxWidth().testTag("wyr_next_button")
                ) { Text("Next question") }
            } else if (!myPick.isNullOrBlank()) {
                Text(
                    text = "Locked in! Waiting for $partnerName to reveal…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (!partnerPick.isNullOrBlank()) {
                Text(
                    text = "$partnerName already picked — tap yours to reveal!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CoupleQuizCard(
    game: CoupleGameSession?,
    currentUserId: String,
    partnerName: String,
    onPick: (String) -> Unit,
    onNextRound: () -> Unit
) {
    val idx = ((game?.promptIndex ?: 0L).toInt()) % CoupleFunData.CoupleQuizList.size
    val item = CoupleFunData.CoupleQuizList[idx]
    val amCreator = game == null || game.creatorUid == currentUserId
    val myPick = if (amCreator) game?.pickCreator else game?.pickPartner
    val partnerPick = if (amCreator) game?.pickPartner else game?.pickCreator
    val bothPicked = !myPick.isNullOrBlank() && !partnerPick.isNullOrBlank()

    Card(
        modifier = Modifier.fillMaxWidth().testTag("quiz_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("✨ Sync Quiz", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Q${game?.round ?: 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(item.question, style = MaterialTheme.typography.bodyLarge)

            item.options.forEach { opt ->
                val selected = myPick == opt
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !bothPicked) { onPick(opt) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(opt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        if (selected) {
                            Text("You", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        }
                        if (bothPicked && partnerPick == opt) {
                            Spacer(Modifier.width(6.dp))
                            Text(partnerName, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }

            if (bothPicked) {
                Text(
                    text = if (myPick == partnerPick) "Same wavelength! ✨" else "Ooh fun difference to know about each other!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = onNextRound,
                    modifier = Modifier.fillMaxWidth().testTag("quiz_next_button")
                ) { Text("Next quiz question") }
            }
        }
    }
}
