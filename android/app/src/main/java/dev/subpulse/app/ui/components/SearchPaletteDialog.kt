package dev.subpulse.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.LocalDate

/** Global Search Palette aligned with Web's ⌘K Palette. */
@Composable
fun SearchPaletteDialog(
    subs: List<SubscriptionDto>,
    methods: List<PaymentMethodDto>,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onOpenSub: (SubscriptionDto) -> Unit,
    onNavigate: (NavRoute) -> Unit,
    onAddSubscription: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = LocalDate.now()
    val methodNames = remember(methods) { methods.associate { it.id to it.name } }
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()

    val matchedSubs = remember(subs, q) {
        subs.filter { sub ->
            q.isEmpty() || listOfNotNull(
                sub.name,
                sub.category,
                sub.datacenter,
                sub.region,
                sub.notes,
                sub.methodId?.let { methodNames[it] },
                sub.tags.joinToString(" "),
            ).any { it.contains(q, ignoreCase = true) }
        }
            .sortedBy { if (BillingEngine.isStopped(it)) 1 else 0 }
            .take(8)
    }

    val matchedRoutes = remember(q) {
        NavRoute.entries.filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(16.dp),
            color = sp.card,
            border = androidx.compose.foundation.BorderStroke(0.8.dp, sp.border),
            shadowElevation = 12.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = sp.label2,
                        modifier = Modifier.padding(start = 8.dp).size(20.dp),
                    )
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜索订阅、分类、机房或页面…", color = sp.label3) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = sp.label2)
                    }
                }
                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .padding(vertical = 6.dp),
                ) {
                    if (matchedSubs.isNotEmpty()) {
                        item {
                            Text(
                                "订阅",
                                style = MaterialTheme.typography.labelSmall,
                                color = sp.label3,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        items(matchedSubs, key = { it.id }) { sub ->
                            val price = BillingEngine.priceAt(sub, today)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onOpenSub(sub)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SubAvatar(sub = sub, size = 28.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        sub.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = sp.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        listOfNotNull(sub.category, sub.datacenter).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sp.label2,
                                    )
                                }
                                Text(
                                    BillingEngine.formatMoney(price, sub.currency, hideAmounts),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label2,
                                )
                            }
                        }
                    }

                    if (matchedRoutes.isNotEmpty()) {
                        item {
                            Text(
                                "页面",
                                style = MaterialTheme.typography.labelSmall,
                                color = sp.label3,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        items(matchedRoutes, key = { it.name }) { route ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onNavigate(route)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(route.icon, contentDescription = null, tint = sp.label2, modifier = Modifier.size(19.dp))
                                Text(route.label, style = MaterialTheme.typography.bodyMedium, color = sp.label, modifier = Modifier.weight(1f))
                                Text("页面", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                            }
                        }
                    }

                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), thickness = 0.6.dp, color = sp.sep)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onAddSubscription()
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = sp.accent, modifier = Modifier.size(19.dp))
                            Text("新建订阅", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = sp.accent)
                        }
                    }
                }
            }
        }
    }
}
