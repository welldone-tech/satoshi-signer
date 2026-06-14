package com.remotesigner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remotesigner.data.ContactWithFingerprints
import com.remotesigner.data.FingerprintValidator
import com.remotesigner.ui.components.AppButton
import com.remotesigner.ui.components.AppButtonVariant
import com.remotesigner.ui.components.BottomSheetOverlay
import com.remotesigner.ui.components.Eyebrow
import com.remotesigner.ui.components.ScreenHeader
import com.remotesigner.ui.icons.AppIcons
import com.remotesigner.ui.theme.LocalVaultColors
import com.remotesigner.ui.theme.LocalVaultShapes
import com.remotesigner.ui.theme.LocalVaultTypography
import java.util.Locale

const val CONTACT_HEADER_ADD_TAG = "contactHeaderAdd"
const val CONTACT_FIELD_NAME_TAG = "contactFieldName"
const val CONTACT_FIELD_NPUB_TAG = "contactFieldNpub"
const val CONTACT_FIELD_FP_TAG = "contactFieldFingerprint"
const val CONTACT_CARD_TAG_PREFIX = "contactCard_"

private sealed interface SheetTarget {
    data object Add : SheetTarget
    data class Edit(val contact: ContactWithFingerprints) : SheetTarget
}

@Composable
fun ContactsScreen(
    contacts: List<ContactWithFingerprints>,
    onBack: () -> Unit,
    onAddContact: (label: String, npub: String?, fingerprint: String?) -> Unit,
    onUpdateContact: (contactId: Long, label: String, npub: String?) -> Unit,
    onAddFingerprint: (contactId: Long, fingerprint: String) -> Unit,
    onDeleteFingerprint: (fingerprintId: Long) -> Unit,
    onDeleteContact: (contactId: Long) -> Unit,
) {
    BackHandler(onBack = onBack)
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current

    var sheet by remember { mutableStateOf<SheetTarget?>(null) }
    // Keep the body rendered through the slide-out animation by latching the
    // last non-null target until the sheet finishes dismissing.
    val lastTarget = remember { mutableStateOf<SheetTarget?>(null) }
    if (sheet != null) lastTarget.value = sheet

    Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        // Inset the scrolling column (not the Box) so the header clears the
        // status bar and content clears the nav bar. The BottomSheetOverlay
        // below stays full-bleed: it is a sibling that applies its own
        // navigationBarsPadding()/imePadding() and whose scrim must cover the
        // whole screen.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .verticalScroll(rememberScrollState()),
        ) {
            ScreenHeader(
                title = "Contacts",
                onBack = onBack,
                right = { HeaderPlusButton(onClick = { sheet = SheetTarget.Add }) },
            )
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
                Text(
                    text = "Cosigners you trust. Matched against PSBT fingerprints to show who's already signed.",
                    style = typography.bodyDim.copy(color = colors.textDim),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Eyebrow(text = "Signers · ${contacts.size}")
                Spacer(modifier = Modifier.height(8.dp))
                if (contacts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        contacts.forEach { c ->
                            ContactCard(
                                contact = c,
                                onClick = { sheet = SheetTarget.Edit(c) },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                AppButton(
                    text = "Add a cosigner",
                    onClick = { sheet = SheetTarget.Add },
                    variant = AppButtonVariant.Secondary,
                    leadingIcon = {
                        IconBox(image = AppIcons.Contacts, sizeDp = 16, tint = colors.text)
                    },
                )
                Spacer(modifier = Modifier.height(22.dp))
                InfoCard()
            }
        }
        BottomSheetOverlay(
            visible = sheet != null,
            onDismiss = { sheet = null },
        ) {
            val body = lastTarget.value
            if (body != null) {
                ContactSheetBody(
                    target = body,
                    onSave = { label, npub, fingerprint ->
                        when (body) {
                            is SheetTarget.Add -> onAddContact(label, npub, fingerprint)
                            is SheetTarget.Edit -> {
                                val contactId = body.contact.contact.id
                                val originalLabel = body.contact.contact.label
                                val originalNpub = body.contact.contact.npub
                                if (label != originalLabel || npub != originalNpub) {
                                    onUpdateContact(contactId, label, npub)
                                }
                                applyFingerprintEdit(
                                    contact = body.contact,
                                    newFingerprintRaw = fingerprint,
                                    onAddFingerprint = onAddFingerprint,
                                    onDeleteFingerprint = onDeleteFingerprint,
                                )
                            }
                        }
                        sheet = null
                    },
                    onRemove = {
                        if (body is SheetTarget.Edit) {
                            onDeleteContact(body.contact.contact.id)
                            sheet = null
                        }
                    },
                    onCancel = { sheet = null },
                )
            }
        }
    }
}

/**
 * Replace-the-first semantics: if the user changes the master fingerprint
 * field in the edit sheet to a different valid value, the prior first
 * fingerprint is deleted and the new one is added. Empty/unchanged field =
 * no fingerprint mutation. Additional fingerprints (rare — pre-redesign
 * data) are preserved so power-user records aren't silently truncated.
 */
private fun applyFingerprintEdit(
    contact: ContactWithFingerprints,
    newFingerprintRaw: String?,
    onAddFingerprint: (Long, String) -> Unit,
    onDeleteFingerprint: (Long) -> Unit,
) {
    val contactId = contact.contact.id
    val first = contact.fingerprints.firstOrNull()
    val normalized = newFingerprintRaw?.let { FingerprintValidator.normalize(it) }
    if (normalized == null) return
    if (normalized == first?.fingerprint) return
    if (contact.fingerprints.any { it.fingerprint == normalized }) return
    if (first != null) onDeleteFingerprint(first.id)
    onAddFingerprint(contactId, normalized)
}

@Composable
private fun HeaderPlusButton(onClick: () -> Unit) {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    Box(
        modifier = Modifier
            .testTag(CONTACT_HEADER_ADD_TAG)
            .size(36.dp)
            .clip(shapes.small)
            .border(1.dp, colors.line, shapes.small)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        IconBox(image = AppIcons.Plus, sizeDp = 16, tint = colors.text)
    }
}

@Composable
private fun IconBox(
    image: ImageVector,
    sizeDp: Int,
    tint: Color,
) {
    val painter = rememberVectorPainter(image = image)
    Image(
        painter = painter,
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = Modifier.size(sizeDp.dp),
    )
}

@Composable
private fun ContactCard(
    contact: ContactWithFingerprints,
    onClick: () -> Unit,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val shapes = LocalVaultShapes.current
    Box(
        modifier = Modifier
            .testTag("$CONTACT_CARD_TAG_PREFIX${contact.contact.id}")
            .fillMaxWidth()
            .clip(shapes.card)
            .border(1.dp, colors.line, shapes.card)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Monogram(label = contact.contact.label)
                Text(
                    text = contact.contact.label,
                    style = typography.body.copy(color = colors.text),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FingerprintChipRow(
                fingerprints = contact.fingerprints.map { it.fingerprint },
                npub = contact.contact.npub,
            )
        }
    }
}

@Composable
private fun Monogram(label: String) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val shapes = LocalVaultShapes.current
    val initials = initialsOf(label)
    // No presence dot until real presence tracking exists. Always-offline
    // would read as "all cosigners are offline" rather than "we don't track
    // this yet", which is worse than no indicator at all.
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(shapes.small)
            .border(1.dp, colors.lineStrong, shapes.small)
            .background(colors.surfaceElev),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = typography.mono.copy(color = colors.text),
        )
    }
}

internal fun initialsOf(label: String): String =
    label.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().toString() }
        .uppercase(Locale.ROOT)
        .ifEmpty { "?" }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FingerprintChipRow(
    fingerprints: List<String>,
    npub: String?,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val shapes = LocalVaultShapes.current
    val hasNpub = !npub.isNullOrBlank()
    if (fingerprints.isEmpty() && !hasNpub) {
        Text(
            text = "No fingerprint",
            style = typography.monoSmall.copy(color = colors.textMute),
        )
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        fingerprints.forEach { fp ->
            Box(
                modifier = Modifier
                    .clip(shapes.pill)
                    .border(1.dp, colors.line, shapes.pill)
                    .background(colors.surfaceSunken)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(text = fp, style = typography.monoSmall.copy(color = colors.textDim))
            }
        }
        if (hasNpub) {
            Box(modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)) {
                Text(
                    text = truncateNpub(npub!!),
                    style = typography.monoSmall.copy(color = colors.textMute),
                )
            }
        }
    }
}

internal fun truncateNpub(value: String): String =
    if (value.length > 16) "${value.take(12)}…${value.takeLast(4)}" else value

@Composable
private fun InfoCard() {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val shapes = LocalVaultShapes.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.card)
            .border(1.dp, colors.line, shapes.card)
            .background(colors.surfaceSunken)
            .padding(14.dp),
    ) {
        Column {
            Eyebrow(text = "How matching works")
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "When a multisig PSBT arrives, each input lists signer fingerprints (8 hex chars). " +
                    "Contacts with a matching fingerprint show up as the named signer in Review.",
                style = typography.bodyDim.copy(color = colors.textDim),
            )
        }
    }
}

@Composable
private fun ContactSheetBody(
    target: SheetTarget,
    onSave: (label: String, npub: String?, fingerprint: String?) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val isNew = target is SheetTarget.Add
    val existing = (target as? SheetTarget.Edit)?.contact

    // Key on a stable identity (add vs contact id) so Room re-enrichment of
    // the captured contact instance doesn't reset the user's in-progress edits.
    val sheetKey: Any = when (target) {
        is SheetTarget.Add -> "add"
        is SheetTarget.Edit -> "edit-${target.contact.contact.id}"
    }
    var name by remember(sheetKey) { mutableStateOf(existing?.contact?.label ?: "") }
    var npub by remember(sheetKey) { mutableStateOf(existing?.contact?.npub ?: "") }
    var fingerprint by remember(sheetKey) {
        mutableStateOf(existing?.fingerprints?.firstOrNull()?.fingerprint ?: "")
    }
    // npub is required for new cosigners, but optional when editing — contacts
    // quick-added from Transaction Review have npub = null and must stay editable.
    val saveEnabled = name.trim().isNotEmpty() && (!isNew || npub.trim().isNotEmpty())
    val fingerprintInvalid =
        fingerprint.isNotEmpty() && FingerprintValidator.normalize(fingerprint) == null

    Column(modifier = Modifier.fillMaxWidth()) {
        Eyebrow(text = if (isNew) "Add cosigner" else "Edit cosigner")
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isNew) "New signer contact" else existing?.contact?.label.orEmpty(),
            style = typography.title.copy(color = colors.text, fontSize = 22.sp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        VaultField(
            label = "Name",
            value = name,
            onValueChange = { if (it.length <= MAX_LABEL_LENGTH) name = it },
            mono = false,
            capitalization = KeyboardCapitalization.Words,
            testTagValue = CONTACT_FIELD_NAME_TAG,
            placeholder = "Alice",
        )
        Spacer(modifier = Modifier.height(12.dp))
        VaultField(
            label = "Nostr pubkey (npub)",
            value = npub,
            onValueChange = { npub = it },
            mono = true,
            testTagValue = CONTACT_FIELD_NPUB_TAG,
            placeholder = "npub1…",
        )
        Spacer(modifier = Modifier.height(12.dp))
        VaultField(
            label = "Master fingerprint (8 hex)",
            value = fingerprint,
            onValueChange = { if (it.length <= 8) fingerprint = it.lowercase(Locale.ROOT) },
            mono = true,
            testTagValue = CONTACT_FIELD_FP_TAG,
            placeholder = "a1b2c3d4",
            error = fingerprintInvalid,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(
                text = if (isNew) "Add cosigner" else "Save",
                onClick = {
                    onSave(
                        name.trim(),
                        npub.trim().ifEmpty { null },
                        fingerprint.takeIf { it.isNotEmpty() && !fingerprintInvalid },
                    )
                },
                variant = AppButtonVariant.Primary,
                enabled = saveEnabled && !fingerprintInvalid,
            )
            if (!isNew) {
                AppButton(
                    text = "Remove contact",
                    onClick = onRemove,
                    variant = AppButtonVariant.Danger,
                )
            }
            AppButton(
                text = "Cancel",
                onClick = onCancel,
                variant = AppButtonVariant.Ghost,
            )
        }
    }
}

@Composable
private fun VaultField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    mono: Boolean,
    testTagValue: String,
    placeholder: String,
    error: Boolean = false,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val shapes = LocalVaultShapes.current
    val textStyle = (if (mono) typography.mono else typography.body).copy(color = colors.text)
    val placeholderStyle =
        (if (mono) typography.mono else typography.body).copy(color = colors.textMute)
    Column {
        Eyebrow(text = label)
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shapes.small)
                .background(colors.surfaceSunken)
                .border(1.dp, if (error) colors.bad else colors.line, shapes.small)
                .heightIn(min = 44.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(capitalization = capitalization),
                    modifier = Modifier.fillMaxWidth().testTag(testTagValue),
                    decorationBox = { inner ->
                        if (value.isEmpty()) {
                            Text(text = placeholder, style = placeholderStyle)
                        }
                        inner()
                    },
                )
            }
        }
    }
}

