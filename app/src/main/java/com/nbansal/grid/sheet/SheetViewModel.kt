package com.nbansal.grid.sheet

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import com.nbansal.grid.draft.DRAFT_VERSION
import com.nbansal.grid.draft.Draft
import com.nbansal.grid.draft.DraftStore
import com.nbansal.grid.draft.defaultDraftName
import com.nbansal.grid.filter.FilterSettings
import com.nbansal.grid.layout.CardTemplate
import com.nbansal.grid.layout.Paper
import com.nbansal.grid.layout.SheetPage
import com.nbansal.grid.render.exportCardJpeg
import com.nbansal.grid.render.CaptionFonts
import com.nbansal.grid.render.FilteredPhotos
import com.nbansal.grid.render.PdfExporter
import com.nbansal.grid.render.PhotoImporter
import com.nbansal.grid.render.PhotoLoader
import com.nbansal.grid.render.SheetRenderer
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface ExportState {
    data object Idle : ExportState
    data class Rendering(val page: Int, val total: Int) : ExportState
    data class Done(val file: File, val pages: Int) : ExportState
    data class Failed(val message: String) : ExportState
}

private const val DRAFT_KEY = "draftId"
private const val MESSAGE_KEY = "printMessage"

class SheetViewModel(app: Application, private val saved: SavedStateHandle = SavedStateHandle()) : AndroidViewModel(app) {
    val paper = Paper.A4
    val loader = PhotoLoader(app.contentResolver)
    val photos = FilteredPhotos(loader)
    val store = DraftStore(File(app.filesDir, "drafts"))
    private val typefaces = HashMap<CaptionFont, Typeface>()
    val renderer = SheetRenderer { f -> typefaces.getOrPut(f) { CaptionFonts.load(app, f) } }

    private var nextId = 1L
    private fun newId() = nextId++

    private val _cards = MutableStateFlow<List<Card>>(emptyList())
    val cards: StateFlow<List<Card>> = _cards.asStateFlow()

    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    val selection: StateFlow<Set<Long>> = _selection.asStateFlow()

    /** Select mode; it can be on with nothing selected. */
    private val _selecting = MutableStateFlow(false)
    val selecting: StateFlow<Boolean> = _selecting.asStateFlow()

    /** The selection when there is one, else the whole sheet. */
    val currentScope: Scope get() = Scope.of(_selection.value)

    private val _export = MutableStateFlow<ExportState>(ExportState.Idle)
    val export: StateFlow<ExportState> = _export.asStateFlow()
    private var exportJob: Job? = null

    /** Sheet-wide default style; cards may override it. */
    private val _style = MutableStateFlow(CardStyle())
    val style: StateFlow<CardStyle> = _style.asStateFlow()

    /** Sheet-wide film filter; cards may override it. */
    private val _filter = MutableStateFlow(FilterSettings())
    val filter: StateFlow<FilterSettings> = _filter.asStateFlow()

    // ---- Undo ---------------------------------------------------------------------------------------------

    internal var clock: () -> Long = SystemClock::elapsedRealtime
    private val history = History<SheetState>({ clock() })
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private fun state() = SheetState(_cards.value, _style.value, _filter.value)

    private fun show(s: SheetState) {
        _cards.value = s.cards
        _style.value = s.style
        _filter.value = s.filter
        val ids = s.cards.map { it.id }.toSet()
        _selection.update { it intersect ids }
        if (ids.isEmpty()) _selecting.value = false
    }

    private fun syncHistory() {
        _canUndo.value = history.canUndo
        _canRedo.value = history.canRedo
    }

    /** Every user change goes through here, so it can be undone. Same [coalesceKey] in quick succession is one step. */
    private fun edit(coalesceKey: String? = null, change: (SheetState) -> SheetState) {
        val before = state()
        val after = change(before)
        if (after == before) return
        show(after)
        history.record(before, coalesceKey)
        syncHistory()
    }

    private fun editCards(coalesceKey: String? = null, change: (List<Card>) -> List<Card>) =
        edit(coalesceKey) { it.copy(cards = change(it.cards)) }

    fun undo() { _fresh.value = emptySet(); history.undo(state())?.let(::show); syncHistory() }
    fun redo() { history.redo(state())?.let(::show); syncHistory() }

    // ---- Developing ---------------------------------------------------------------------------------------

    private val _fresh = MutableStateFlow<Set<Long>>(emptySet())
    /** Newly added cards the page has not yet shown "developing". */
    val fresh: StateFlow<Set<Long>> = _fresh.asStateFlow()

    /** The page is about to develop [ids]: each card does so only once. */
    fun takeFresh(ids: Set<Long>) = _fresh.update { it - ids }

    // ---- Style, filter and looks ----------------------------------------------------------------------------

    fun updateStyle(scope: Scope, coalesceKey: String? = null, transform: (CardStyle) -> CardStyle) =
        edit(coalesceKey?.let { "style:$it:$scope" }) { it.updateStyle(scope, transform) }

    fun updateFilter(scope: Scope, coalesceKey: String? = null, transform: (FilterSettings) -> FilterSettings) =
        edit(coalesceKey?.let { "filter:$it:$scope" }) { it.updateFilter(scope, transform) }

    fun effectiveStyle(scope: Scope): CardStyle = state().effectiveStyle(scope)
    fun effectiveFilter(scope: Scope): FilterSettings = state().effectiveFilter(scope)

    private val lookStore = LookStore(File(app.filesDir, "looks.json"))
    private val _looks = MutableStateFlow(Looks.BuiltIn + lookStore.load())
    /** Built-in looks, then the user's own. */
    val looks: StateFlow<List<Look>> = _looks.asStateFlow()

    fun applyLook(scope: Scope, look: Look) = edit { it.applyLook(scope, look) }
    fun matchingLook(scope: Scope): Look? = state().matchingLook(scope, _looks.value)

    /** All: back to Classic. Cards: back to whatever the sheet wears. */
    fun resetLook(scope: Scope) = edit { s ->
        when (scope) {
            Scope.All -> s.applyLook(scope, Looks.Classic)
            is Scope.Cards -> s.copy(cards = s.cards.map { if (it.id in scope) it.copy(styleOverride = null, filterOverride = null) else it })
        }
    }

    /** Saves what [scope] wears now as a custom look; null when [name] is blank. */
    fun saveLook(name: String, scope: Scope = currentScope): Look? {
        val n = name.trim().take(MAX_LOOK_NAME).ifEmpty { return null }
        val look = Look(UUID.randomUUID().toString(), n, effectiveStyle(scope), effectiveFilter(scope), custom = true)
        setCustomLooks(_looks.value.filter { it.custom } + look)
        return look
    }

    fun deleteLook(id: String) = setCustomLooks(_looks.value.filter { it.custom && it.id != id })

    private fun setCustomLooks(custom: List<Look>) {
        _looks.value = Looks.BuiltIn + custom
        lookStore.save(custom)
    }

    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()
    fun setName(n: String) { _name.value = n.trim().ifEmpty { _name.value }.take(60) }

    /** The message for the print shop once the user has edited it; null while it follows the page count. */
    val printMessage: StateFlow<String?> = saved.getStateFlow(MESSAGE_KEY, null)
    fun setPrintMessage(text: String) { saved[MESSAGE_KEY] = text }

    // ---- Drafts -----------------------------------------------------------------------------------------

    private var draftId: String? = null
    private var createdAt = 0L
    private var lastSaved: Draft? = null
    private val saveLock = Mutex()
    private val _drafts = MutableStateFlow<List<Draft>>(emptyList())
    val drafts: StateFlow<List<Draft>> = _drafts.asStateFlow()
    private val draftThumbs = LruCache<String, Bitmap>(24)

    @OptIn(FlowPreview::class)
    private val autosave = viewModelScope.launch {
        combine(_cards, _style, _filter, _name) { _, _, _, _ -> }
            .debounce(500)
            .collect { saveIfChanged() }
    }

    private fun snapshot(): Draft? {
        val id = draftId ?: return null
        return Draft(
            id, _name.value, createdAt, System.currentTimeMillis(), _cards.value, _style.value, _filter.value,
            lastSaved?.groupByShape ?: true, DRAFT_VERSION,
        )
    }

    /** Writes the open draft when it differs from what is on disk. Atomic; serialised with other saves. */
    suspend fun saveIfChanged() {
        val d = snapshot() ?: return
        saveLock.withLock {
            if (lastSaved?.sameContent(d) == true) return
            withContext(Dispatchers.IO) { store.save(d) }
            lastSaved = d
        }
    }

    /** Saves right now (screen left / app stopped); survives viewModelScope cancellation. */
    fun flush() { ioScope.launch { saveIfChanged() } }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun refreshDrafts() {
        saveIfChanged()
        val list = withContext(Dispatchers.IO) { saveLock.withLock { store.list() } }
        _drafts.value = list
    }

    /** Id of the open draft, or null. */
    private val _openId = MutableStateFlow<String?>(null)
    val openId: StateFlow<String?> = _openId.asStateFlow()

    /** True while the sheet that was open before process death is being read back. */
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Bumped whenever another draft takes over, to drop late loads and imports. */
    private var generation = 0

    private fun setOpen(id: String?) {
        draftId = id
        _openId.value = id
        saved[DRAFT_KEY] = id
    }

    private fun resetTo(d: Draft?) {
        generation++
        _fresh.value = emptySet()
        if (d == null || d.id != saved.get<String>(DRAFT_KEY)) saved[MESSAGE_KEY] = null
        draftId = null
        history.clear()
        syncHistory()
        _cards.value = d?.cards ?: emptyList()
        _style.value = d?.sheetStyle ?: CardStyle()
        _filter.value = d?.sheetFilter ?: FilterSettings()
        _name.value = d?.name ?: defaultDraftName(LocalDate.now())
        stopSelecting()
        nextId = (d?.cards?.maxOfOrNull { it.id } ?: 0L) + 1
        createdAt = d?.createdAt ?: System.currentTimeMillis()
        lastSaved = d
        _loading.value = false
        setOpen(d?.id)
    }

    /** Creates a draft from freshly picked photos and makes it the open sheet. */
    fun startNewSheet(uris: List<Uri>) {
        resetTo(null)
        setOpen(UUID.randomUUID().toString())
        val w = build(uris.take(MAX_PHOTOS), CardTemplate.Mini, MAX_PHOTOS)
        _cards.value = w
        _fresh.value = w.mapTo(HashSet()) { it.id }
        flush() // on disk at once, so it can be reopened if the process dies
        importPhotos(w)
    }

    suspend fun openDraft(id: String): Boolean {
        saveIfChanged()
        val request = ++generation
        val d = withContext(Dispatchers.IO) { saveLock.withLock { store.load(id)?.also { store.prunePhotos(it) } } }
        if (request != generation) return false
        if (d == null) return false
        resetTo(d)
        // Finish copying photos whose import was interrupted (e.g. the app was closed mid-import).
        importPhotos(d.cards.filter { c -> c.slots.any { it.uri?.startsWith("content:") == true } })
        return true
    }

    suspend fun renameDraft(id: String, name: String) {
        withContext(Dispatchers.IO) { saveLock.withLock { store.rename(id, name.trim().take(60).ifEmpty { "Untitled" }, System.currentTimeMillis()) } }
        refreshDrafts()
    }

    suspend fun duplicateDraft(id: String) {
        withContext(Dispatchers.IO) {
            saveLock.withLock {
                val src = store.load(id) ?: return@withLock
                store.duplicate(id, UUID.randomUUID().toString(), "${src.name} copy".take(60), System.currentTimeMillis())
            }
        }
        refreshDrafts()
    }

    suspend fun deleteDraft(id: String) {
        withContext(Dispatchers.IO) { saveLock.withLock { store.delete(id) } }
        if (draftId == id) { generation++; lastSaved = null; history.clear(); syncHistory(); setOpen(null) }
        refreshDrafts()
    }

    /** Page-1 thumbnail of a stored draft, cached per revision and size. */
    suspend fun draftThumbnail(d: Draft, pxPerMm: Float = 2.4f): Bitmap? {
        val key = "${d.id}:${d.updatedAt}:$pxPerMm"
        draftThumbs.get(key)?.let { return it }
        val page = packCards(d.cards).firstOrNull() ?: return null
        return renderPreview(page, d.cards, d.sheetStyle, d.sheetFilter, pxPerMm).also { draftThumbs.put(key, it) }
    }

    /** Copies [uri] to [dest] and reads its EXIF. Replaceable in tests. */
    internal var importer: suspend (Uri, File) -> Pair<Boolean, PhotoMeta> = { uri, dest ->
        val meta = PhotoMetaReader.read(getApplication(), uri)
        withContext(Dispatchers.IO) { PhotoImporter.import(getApplication(), uri, dest, meta.date) } to meta
    }

    private fun newPhotoFile(id: String) = File(store.photosDir(id), "${UUID.randomUUID()}.jpg")

    /**
     * Copies every photo of [added] into the draft folder in the background and swaps the uri for the copy,
     * filling blank date/place from EXIF. Not an undo step: the undo snapshots are patched too.
     */
    private fun importPhotos(added: List<Card>) {
        val id = draftId ?: return
        val mine = generation
        viewModelScope.launch {
            for (original in added.flatMap { c -> c.slots.mapNotNull { it.uri } }.distinct()) {
                if (generation != mine) return@launch
                if (original.startsWith("file://")) continue
                val dest = newPhotoFile(id)
                val (ok, meta) = importer(Uri.parse(original), dest)
                if (generation != mine) { dest.delete(); return@launch }
                val copy = if (ok) store.fileUri(dest) else null
                _cards.value = patchImport(_cards.value, original, copy, meta)
                history.patch { it.copy(cards = patchImport(it.cards, original, copy, meta)) }
            }
        }
    }

    /** Puts a newly picked photo into one window of a card, as one undo step once it has been copied. */
    fun replacePhoto(cardId: Long, slot: Int, uri: Uri): Job {
        val id = draftId
        val mine = generation
        return viewModelScope.launch {
            if (id == null) return@launch
            val dest = newPhotoFile(id)
            val (ok, meta) = importer(uri, dest)
            if (generation != mine) { dest.delete(); return@launch }
            val photo = if (ok) store.fileUri(dest) else uri.toString()
            updateCard(cardId) { c ->
                val slots = c.slots.mapIndexed { i, s -> if (i == slot) Slot(photo, memo = s.memo) else s }
                // A date or place not on show still describes the old photo: take the new one's.
                if (slot != 0) c.copy(slots = slots) else c.copy(
                    slots = slots,
                    date = if (c.showDate) c.date else meta.date ?: c.date,
                    location = if (c.showPlace) c.location else meta.location.ifBlank { c.location },
                )
            }
        }
    }

    private fun build(uris: List<Uri>, t: CardTemplate, room: Int): List<Card> =
        uris.map { it.toString() }.chunked(t.windowCount).take(room).map { newCard(newId(), t, it) }

    /** New cards use the sheet's shape when all cards share one, else Mini. */
    fun addPhotos(uris: List<Uri>) {
        val cards = _cards.value
        val t = commonTemplate(cards) ?: CardTemplate.Mini
        val room = minOf(MAX_PHOTOS - cards.size, MAX_PRINTED - expandCopies(cards).size).coerceAtLeast(0)
        val w = build(uris, t, room)
        _fresh.update { ids -> ids + w.map { it.id } }
        editCards { it + w }
        importPhotos(w)
    }

    // ---- Card edits -----------------------------------------------------------------------------------------

    fun updateCard(id: Long, coalesceKey: String? = null, change: (Card) -> Card) =
        editCards(coalesceKey) { l -> l.map { if (it.id == id) change(it) else it } }

    /** Replaces the card with the same id by [card]. */
    fun replace(card: Card, coalesceKey: String? = null) = updateCard(card.id, coalesceKey) { card }

    fun setCaption(id: Long, text: String) =
        updateCard(id, "caption:$id") { it.copy(caption = text.take(it.template.captionMax)) }

    /**
     * Picks, or accepts (pass the card's own date), the date and shows it. Null hides it: under Auto the stored
     * date is kept as a suggestion, under an explicit layout it has to be removed to disappear.
     */
    fun setDate(id: Long, date: LocalDate?) = updateCard(id) { c ->
        if (date != null) c.copy(date = date, showDate = true)
        else c.copy(showDate = false, date = c.date.takeIf { c.rawStyle(_style.value).layout == null })
    }

    /** Typing, or accepting the card's own place, shows it; empty text removes it. Null hides it, like [setDate]. */
    fun setPlace(id: Long, place: String?) = updateCard(id, place?.let { "place:$id" }) { c ->
        if (place != null) c.copy(location = place.take(MAX_LOCATION), showPlace = place.isNotBlank())
        else c.copy(showPlace = false, location = if (c.rawStyle(_style.value).layout == null) c.location else "")
    }

    /** Pan and zoom of one window; a whole gesture is one undo step. */
    fun setCrop(id: Long, slot: Int, zoom: Float, panX: Float, panY: Float) = updateCard(id, "crop:$id:$slot") { c ->
        c.copy(slots = c.slots.mapIndexed { i, s -> if (i == slot) s.copy(zoom = zoom, panX = panX, panY = panY) else s })
    }

    fun applyCaptionToAll(from: Card) = editCards { l ->
        l.map { c ->
            c.copy(
                caption = from.caption.take(c.template.captionMax),
                slots = c.slots.map { s -> s.memo?.let { s.copy(memo = it.copy(caption = from.caption)) } ?: s },
            )
        }
    }

    fun remove(id: Long) = remove(setOf(id))

    fun remove(ids: Set<Long>) = editCards { l -> l.filterNot { it.id in ids } }

    fun removeSelected() = remove(_selection.value)

    /** Puts a copy of each selected card right after it. The originals stay selected. */
    fun duplicateSelected() = editCards { cards ->
        val ids = _selection.value
        var room = MAX_PRINTED - expandCopies(cards).size
        cards.flatMap { c ->
            if (c.id !in ids || c.copies > room) listOf(c)
            else { room -= c.copies; listOf(c, c.copy(id = newId())) }
        }
    }

    /** Moves the card at [from] to position [to] (drag to reorder). */
    fun move(from: Int, to: Int, coalesceKey: String? = null) = editCards(coalesceKey) { l ->
        if (from !in l.indices || to !in l.indices || from == to) l else l.toMutableList().also { it.add(to, it.removeAt(from)) }
    }

    fun setCopies(scope: Scope, n: Int) = editCards { withCopies(it, scope, n) }

    /** One more copy of each of [ids], while there is room. */
    fun addCopy(ids: Set<Long>) = editCards { cards ->
        ids.fold(cards) { l, id ->
            val c = l.firstOrNull { it.id == id } ?: return@fold l
            withCopies(l, Scope.Cards(setOf(id)), c.copies + 1)
        }
    }

    // ---- Selection ------------------------------------------------------------------------------------------

    fun startSelecting(id: Long? = null) {
        _selecting.value = true
        if (id != null) _selection.update { it + id }
    }

    fun stopSelecting() {
        _selecting.value = false
        _selection.value = emptySet()
    }

    fun toggleSelect(id: Long) {
        _selecting.value = true
        _selection.update { if (id in it) it - id else it + id }
    }

    fun selectAll() {
        _selecting.value = true
        _selection.value = _cards.value.map { it.id }.toSet()
    }

    /** Deselects everything but stays in select mode. */
    fun clearSelection() { _selection.value = emptySet() }

    fun applyShape(templateId: String, scope: Scope = currentScope) {
        if (scope is Scope.Cards && scope.ids.isEmpty()) return
        val ids = (scope as? Scope.Cards)?.ids.orEmpty()
        editCards { applyShape(it, ids, templateId, ::newId) }
        stopSelecting()
    }

    private val cardThumbs = LruCache<String, Bitmap>(160)

    private fun cardBitmap(card: Card, style: CardStyle, bitmaps: List<Bitmap?>, maxPx: Float): Bitmap {
        val t = card.template
        val ppm = maxPx / maxOf(t.cardWidthMm, t.cardHeightMm)
        val bmp = Bitmap.createBitmap(
            (t.cardWidthMm * ppm).toInt().coerceAtLeast(1), (t.cardHeightMm * ppm).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bmp)
        canvas.scale(ppm, ppm)
        renderer.drawCard(canvas, card, style, bitmaps, 1, preview = true)
        return bmp
    }


    /**
     * The card the look thumbnails show: the first card in [scope] (the one being edited, or the first selected)
     * with its photo and caption, on a Mini. Equal for equal content, so it can key a recomposition.
     */
    fun lookSample(cards: List<Card>, scope: Scope = Scope.All): Card {
        val inScope = cards.filter { it.id in scope }.ifEmpty { cards }
        val c = inScope.firstOrNull { it.filledSlots.isNotEmpty() } ?: inScope.firstOrNull()
        return Card(
            id = 0, slots = listOf(c?.filledSlots?.firstOrNull() ?: Slot()),
            caption = c?.caption?.take(CardTemplate.Mini.captionMax)?.ifBlank { null } ?: "hello",
            date = c?.date ?: LocalDate.now(), location = c?.location.orEmpty(),
            showDate = c?.showDate == true, showPlace = c?.showPlace == true,
        )
    }

    /** [sample] wearing [look], [widthPx] wide and 54:78, trimmed a little above and below the Mini card. */
    suspend fun lookThumbnail(sample: Card, look: Look, widthPx: Int): Bitmap {
        val key = "L|${sample.hashCode()}|${look.style.hashCode()}|${look.filter.hashCode()}|$widthPx"
        cardThumbs.get(key)?.let { return it }
        val photo = sample.slots[0].uri?.let { photos.sample(it, look.filter, widthPx * 2) }
        return withContext(Dispatchers.Default) {
            val t = sample.template
            val full = cardBitmap(sample, look.style, listOf(photo), widthPx * t.cardHeightMm / t.cardWidthMm)
            val ppm = full.height / t.cardHeightMm
            val h = (full.width * 78 / 54).coerceAtMost(full.height)
            Bitmap.createBitmap(full, 0, (3 * ppm).toInt().coerceAtMost(full.height - h), full.width, h)
        }.also { cardThumbs.put(key, it) }
    }

    /** Thumbnail of one card as it prints, cached by content. */
    suspend fun cardThumbnail(card: Card, sheetStyle: CardStyle, sheetFilter: FilterSettings, maxPx: Int = 260): Bitmap {
        val key = "${card.hashCode()}|${sheetStyle.hashCode()}|${sheetFilter.hashCode()}|$maxPx"
        cardThumbs.get(key)?.let { return it }
        val bitmaps = card.slots.indices.map { photos.preview(card, it, card.filterFor(sheetFilter)) }
        return withContext(Dispatchers.Default) { cardBitmap(card, sheetStyle, bitmaps, maxPx.toFloat()) }.also { cardThumbs.put(key, it) }
    }

    /** Renders one page into a bitmap at [pxPerMm] using the same renderer as the PDF. */
    suspend fun renderPreview(page: SheetPage, all: List<Card>, sheetStyle: CardStyle, sheetFilter: FilterSettings, pxPerMm: Float): Bitmap {
        val bitmaps = HashMap<Pair<Int, Int>, Bitmap>()
        for (item in page.items) {
            val c = all[item.index]
            c.slots.indices.forEach { k -> photos.preview(c, k, c.filterFor(sheetFilter))?.let { bitmaps[item.index to k] = it } }
        }
        return withContext(Dispatchers.Default) {
            val bmp = Bitmap.createBitmap(
                (paper.widthMm * pxPerMm).toInt(), (paper.heightMm * pxPerMm).toInt(), Bitmap.Config.ARGB_8888,
            )
            val canvas = Canvas(bmp)
            canvas.scale(pxPerMm, pxPerMm)
            renderer.drawPage(canvas, paper, page, all, sheetStyle, { ci, k -> bitmaps[ci to k] }, preview = true)
            bmp
        }
    }

    private val exportDir get() = File(getApplication<Application>().cacheDir, "exports")

    /** A JPEG of just this card, for sharing. */
    suspend fun exportCardImage(card: Card): File {
        val cards = _cards.value
        val ordinal = 1 + cards.takeWhile { it.id != card.id }.count { it.templateId == card.templateId }
        val filter = card.filterFor(_filter.value)
        return exportCardJpeg(renderer, exportDir, card, _style.value, ordinal) { slot, pxPerMm -> photos.forPrint(card, slot, filter, pxPerMm) }
    }

    /** Writes the PDF. Replaceable in tests. */
    internal var exporter: suspend (SheetState, File, (Int, Int) -> Unit) -> PdfExporter.Result = { sheet, dir, onProgress ->
        PdfExporter(renderer, photos, dir).export(sheet.cards, sheet.style, sheet.filter, paper, onProgress)
    }
    private var exportedSheet: SheetState? = null

    /** Makes the PDF of the sheet as it is now; does nothing while that very PDF is being made or is ready. */
    fun startExport() {
        val sheet = state()
        if (sheet.cards.isEmpty()) return
        val previous = exportJob
        val ready = (_export.value as? ExportState.Done)?.file?.exists() == true
        if (sheet == exportedSheet && (previous?.isActive == true || ready)) return
        previous?.cancel()
        exportedSheet = sheet
        _export.value = ExportState.Rendering(1, packCards(sheet.cards).size)
        val dir = exportDir
        exportJob = viewModelScope.launch {
            previous?.join() // a cancelled export still tidies up its file
            try {
                val r = exporter(sheet, dir) { p, t -> if (isActive) _export.value = ExportState.Rendering(p, t) }
                ensureActive()
                _export.value = ExportState.Done(r.file, r.pages)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _export.value = ExportState.Failed(e.message ?: "Export failed")
            }
        }
    }

    fun dismissExport() {
        exportJob?.cancel()
        _export.value = ExportState.Idle
    }

    // Last, so everything above is initialised.
    init {
        saved.get<String>(DRAFT_KEY)?.let { id ->
            _loading.value = true
            // Posted, not immediate: a quick disk read must not finish inside the constructor.
            viewModelScope.launch(Dispatchers.Main) {
                if (!openDraft(id) && draftId == null) setOpen(null)
                _loading.value = false
            }
        }
    }
}
