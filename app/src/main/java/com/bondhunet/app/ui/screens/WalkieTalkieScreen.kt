package com.bondhunet.app.ui.screens

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.network.PttVoice
import com.bondhunet.app.ui.components.ErrorCard
import com.bondhunet.app.ui.components.InfoCard

/**
 * Push-to-talk + 1-1 voice/video calling over the local network.
 * Everything here requires a real connected peer: when none is connected
 * the screen says so honestly and the buttons do nothing.
 */
@Composable
fun WalkieTalkieScreen(app: BondhuNetApp) {
    val pttState by app.ptt.state.collectAsState()
    val videoAvailable by app.videoCall.isAvailable.collectAsState()
    val peers = MeshService.connectedPeersStatic()
    val peerHost = peers.firstOrNull()

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (peerHost == null) {
            ErrorCard(stringResource(R.string.ptt_no_peer))
        } else {
            InfoCard(stringResource(R.string.connected) + ": $peerHost")
        }

        // Big hold-to-talk button.
        Card(
            shape = CircleShape,
            modifier = Modifier
                .size(180.dp)
                .pointerInput(peerHost) {
                    detectTapGestures(
                        onPress = {
                            if (peerHost != null) {
                                app.ptt.isPeerConnected = true
                                app.ptt.startTalking(peerHost)
                            }
                            tryAwaitRelease()
                            app.ptt.stopTalking()
                        }
                    )
                }
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(48.dp))
                Text(
                    when (pttState) {
                        PttVoice.State.TALKING -> stringResource(R.string.ptt_talking)
                        PttVoice.State.IN_CALL -> stringResource(R.string.call_in_progress)
                        else -> stringResource(R.string.ptt_hold)
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        Text(
            when (pttState) {
                PttVoice.State.TALKING -> stringResource(R.string.ptt_release)
                PttVoice.State.IN_CALL -> stringResource(R.string.call_in_progress)
                else -> stringResource(R.string.ptt_idle)
            },
            style = MaterialTheme.typography.bodyMedium
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (peerHost != null) {
                        app.ptt.isPeerConnected = true
                        app.ptt.startCall(peerHost)
                    }
                },
                enabled = peerHost != null && pttState != PttVoice.State.IN_CALL,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Call, contentDescription = null)
                Text(stringResource(R.string.voice_call))
            }
            Button(
                onClick = { app.ptt.endCall() },
                enabled = pttState == PttVoice.State.IN_CALL,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.CallEnd, contentDescription = null)
                Text(stringResource(R.string.end_call))
            }
        }

        Button(
            onClick = {
                if (peerHost != null && videoAvailable) {
                    app.videoCall.startCall(peerHost) { }
                }
            },
            enabled = peerHost != null && videoAvailable,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Videocam, contentDescription = null)
            Text(stringResource(R.string.video_call))
        }
        if (!videoAvailable) {
            Text(
                stringResource(R.string.video_unavailable),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
