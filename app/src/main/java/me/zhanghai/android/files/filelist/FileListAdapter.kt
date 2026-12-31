/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import java8.nio.file.Path
import me.zhanghai.android.fastscroll.PopupTextProvider
import me.zhanghai.android.files.R
import me.zhanghai.android.files.coil.AppIconPackageName
import me.zhanghai.android.files.compat.foregroundCompat
import me.zhanghai.android.files.compat.getDrawableCompat
import me.zhanghai.android.files.compat.isSingleLineCompat
import me.zhanghai.android.files.databinding.FileItemGridBinding
import me.zhanghai.android.files.databinding.FileItemListBinding
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.fileSize
import me.zhanghai.android.files.file.formatShort
import me.zhanghai.android.files.file.iconRes
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.common.isEncrypted
import me.zhanghai.android.files.provider.github.isGitHubPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.AnimatedListAdapter
import me.zhanghai.android.files.ui.CheckableForegroundLinearLayout
import me.zhanghai.android.files.ui.CheckableItemBackground
import me.zhanghai.android.files.util.isMaterial3Theme
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.valueCompat
import java.util.Locale
import kotlin.math.roundToInt

class FileListAdapter(
    private val listener: Listener
) : AnimatedListAdapter<FileItem, FileListAdapter.ViewHolder>(CALLBACK), PopupTextProvider {
    private var isSearching = false

    private lateinit var _viewType: FileViewType
    var viewType: FileViewType
        get() = _viewType
        set(value) {
            _viewType = value
            if (!isSearching) {
                super.replace(list, true)
            }
        }

    private lateinit var _sortOptions: FileSortOptions
    var sortOptions: FileSortOptions
        get() = _sortOptions
        set(value) {
            _sortOptions = value
            if (!isSearching) {
                val sortedList = list.sortedWith(value.createComparator())
                super.replace(sortedList, true)
                rebuildFilePositionMap()
            }
        }

    var pickOptions: PickOptions? = null
        set(value) {
            field = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    private val selectedFiles = fileItemSetOf()

    private val filePositionMap = mutableMapOf<Path, Int>()

    private lateinit var _nameEllipsize: TextUtils.TruncateAt
    var nameEllipsize: TextUtils.TruncateAt
        get() = _nameEllipsize
        set(value) {
            _nameEllipsize = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    // Pinchy: folder style
    var folderStyle = FolderStyle.CLASSIC
        set(value) {
            if (field == value) {
                return
            }
            field = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_RELOAD)
        }

    // Pinchy: list thumbnail zoom or grid tile zoom, where 1 is normal.
    var zoom = 1f
        set(value) {
            if (field == value) {
                return
            }
            field = value
            // Grid holders are invalidated by actual cell width, not every fractional pinch.
            if (!this::_viewType.isInitialized || _viewType == FileViewType.LIST) {
                notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
            }
        }

    var gridCellDp = 144f
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    var textFont = FileTextFont.ROUNDED
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    var textScale = 1f
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    // Pinchy: load thumbnails again at their new size after a zoom.
    fun reloadThumbnails() {
        notifyItemRangeChanged(0, itemCount, PAYLOAD_RELOAD)
    }

    fun replaceSelectedFiles(files: FileItemSet) {
        val changedFiles = fileItemSetOf()
        val iterator = selectedFiles.iterator()
        while (iterator.hasNext()) {
            val file = iterator.next()
            if (file !in files) {
                iterator.remove()
                changedFiles.add(file)
            }
        }
        for (file in files) {
            if (file !in selectedFiles) {
                selectedFiles.add(file)
                changedFiles.add(file)
            }
        }
        for (file in changedFiles) {
            val position = filePositionMap[file.path]
            position?.let { notifyItemChanged(it, PAYLOAD_STATE_CHANGED) }
        }
    }

    private fun selectFile(file: FileItem) {
        if (!isFileSelectable(file)) {
            return
        }
        val selected = file in selectedFiles
        val pickOptions = pickOptions
        if (!selected && pickOptions != null && !pickOptions.allowMultiple) {
            listener.clearSelectedFiles()
        }
        listener.selectFile(file, !selected)
    }

    fun selectAllFiles() {
        val files = fileItemSetOf()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            if (isFileSelectable(file)) {
                files.add(file)
            }
        }
        listener.selectFiles(files, true)
    }

    private fun isFileSelectable(file: FileItem): Boolean {
        val pickOptions = pickOptions ?: return true
        return when (pickOptions.mode) {
            PickOptions.Mode.OPEN_FILE, PickOptions.Mode.CREATE_FILE ->
                !file.attributes.isDirectory &&
                    pickOptions.mimeTypes.any { it.match(file.mimeType) }
            PickOptions.Mode.OPEN_DIRECTORY -> file.attributes.isDirectory
        }
    }

    override fun clear() {
        super.clear()

        rebuildFilePositionMap()
    }

    @Deprecated("", ReplaceWith("replaceListAndSearching(list, searching)"))
    override fun replace(list: List<FileItem>, clear: Boolean) {
        throw UnsupportedOperationException()
    }

    fun replaceListAndIsSearching(list: List<FileItem>, isSearching: Boolean) {
        val clear = this.isSearching != isSearching
        this.isSearching = isSearching
        val sortedList = if (!isSearching) list.sortedWith(sortOptions.createComparator()) else list
        super.replace(sortedList, clear)
        rebuildFilePositionMap()
    }

    private fun rebuildFilePositionMap() {
        filePositionMap.clear()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            filePositionMap[file.path] = index
        }
    }

    override fun getItemViewType(position: Int): Int = viewType.ordinal

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val viewType = FileViewType.entries[viewType]
        val inflater = parent.context.layoutInflater
        val holder = when (viewType) {
            FileViewType.LIST -> ViewHolder(FileItemListBinding.inflate(inflater, parent, false))
            FileViewType.GRID -> ViewHolder(FileItemGridBinding.inflate(inflater, parent, false))
        }
        return holder.apply {
            itemLayout.apply {
                val context = context
                val isMaterial3Theme = context.isMaterial3Theme
                if (viewType == FileViewType.GRID && isMaterial3Theme) {
                    foregroundCompat =
                        context.getDrawableCompat(R.drawable.file_item_grid_foreground_material3)
                }
                background = if (viewType == FileViewType.GRID && isMaterial3Theme) {
                    CheckableItemBackground.create(4f, 12f, context)
                } else {
                    CheckableItemBackground.create(0f, 0f, context)
                }
            }
            thumbnailOutlineView?.apply {
                val context = context
                if (context.isMaterial3Theme) {
                    background = context.getDrawableCompat(
                        R.drawable.file_item_grid_thumbnail_outline_material3
                    )
                }
            }
            popupMenu = PopupMenu(menuButton.context, menuButton)
                .apply { inflate(R.menu.file_item) }
            menuButton.setOnClickListener { popupMenu.show() }
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        throw UnsupportedOperationException()
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: List<Any>) {
        val file = getItem(position)
        val isDirectory = file.attributes.isDirectory
        val isEnabled = isFileSelectable(file) || isDirectory
        holder.itemLayout.isEnabled = isEnabled
        holder.menuButton.isEnabled = isEnabled
        val menu = holder.popupMenu.menu
        val path = file.path
        val hasPickOptions = pickOptions != null
        val isReadOnly = path.fileSystem.isReadOnly
        menu.findItem(R.id.action_cut).isVisible = !hasPickOptions && !isReadOnly
        menu.findItem(R.id.action_copy).isVisible = !hasPickOptions
        val checked = file in selectedFiles
        holder.itemLayout.isChecked = checked
        holder.nameText.apply {
            if (isSingleLineCompat) {
                val nameEllipsize = nameEllipsize
                ellipsize = nameEllipsize
                isSelected = nameEllipsize == TextUtils.TruncateAt.MARQUEE
            }
        }
        holder.applyTextScale(textScale, textFont, zoom, gridCellDp)
        holder.applyZoom(zoom, gridCellDp, isDirectory)
        if (payloads.isNotEmpty() && PAYLOAD_RELOAD !in payloads) {
            return
        }
        bindViewHolderAnimation(holder)
        holder.itemLayout.apply {
            setOnClickListener {
                if (selectedFiles.isEmpty()) {
                    listener.openFile(file)
                } else {
                    selectFile(file)
                }
            }
            setOnLongClickListener {
                if (selectedFiles.isEmpty()) {
                    selectFile(file)
                } else {
                    listener.openFile(file)
                }
                true
            }
        }
        holder.iconLayout.setOnClickListener { selectFile(file) }
        // Pinchy: folders are drawn in the chosen style.
        // val iconRes = file.mimeType.iconRes
        val iconRes = if (isDirectory) folderStyle.iconRes else file.mimeType.iconRes
        holder.iconImage.apply {
            // Grid already displays a large icon or thumbnail; only list needs this copy.
            isVisible = holder.thumbnailIconImage == null
            setImageResource(iconRes)
        }
        holder.directoryThumbnailImage?.apply {
            isVisible = isDirectory
            setImageResource(folderStyle.thumbnailRes)
        }
        holder.thumbnailOutlineView?.isVisible = !isDirectory
        val supportsThumbnail = file.supportsThumbnail
        val shouldLoadThumbnailIcon = supportsThumbnail && holder.thumbnailIconImage != null &&
            file.mimeType.isApk
        val attributes = file.attributes
        holder.thumbnailIconImage?.apply {
            dispose()
            isVisible = !isDirectory
            setImageResource(iconRes)
            if (shouldLoadThumbnailIcon) {
                load(path to attributes)
            }
        }
        holder.thumbnailImage.apply {
            dispose()
            setImageDrawable(null)
            val shouldLoadThumbnail = supportsThumbnail && !shouldLoadThumbnailIcon
            isVisible = shouldLoadThumbnail
            if (shouldLoadThumbnail) {
                load(path to attributes) {
                    listener { _, _ ->
                        val iconImage = holder.thumbnailIconImage ?: holder.iconImage
                        iconImage.isVisible = false
                    }
                }
            }
        }
        holder.appIconBadgeImage.apply {
            dispose()
            setImageDrawable(null)
            val appDirectoryPackageName = file.appDirectoryPackageName
            val hasAppIconBadge = appDirectoryPackageName != null
            isVisible = hasAppIconBadge
            if (hasAppIconBadge) {
                load(AppIconPackageName(appDirectoryPackageName!!))
            }
        }
        holder.badgeImage.apply {
            val badgeIconRes = if (file.attributesNoFollowLinks.isSymbolicLink) {
                if (file.isSymbolicLinkBroken) {
                    R.drawable.error_badge_icon_18dp
                } else {
                    R.drawable.symbolic_link_badge_icon_18dp
                }
            } else if (file.attributesNoFollowLinks.isEncrypted()) {
                R.drawable.encrypted_badge_icon_18dp
            } else {
                null
            }
            val hasBadge = badgeIconRes != null
            isVisible = hasBadge
            if (hasBadge) {
                setImageResource(badgeIconRes!!)
            } else {
                setImageDrawable(null)
            }
        }
        holder.nameText.text = file.name
        holder.descriptionText?.text = if (isDirectory) {
            null
        } else {
            val context = holder.descriptionText!!.context
            val lastModificationTime = attributes.lastModifiedTime().toInstant()
                .formatShort(context)
            val size = attributes.fileSize.formatHumanReadable(context)
            val descriptionSeparator = context.getString(R.string.file_item_description_separator)
            // Pinchy: GitHub drives have no file dates, so only the size is shown.
            // listOf(lastModificationTime, size).joinToString(descriptionSeparator)
            if (path.isGitHubPath) {
                size
            } else {
                listOf(lastModificationTime, size).joinToString(descriptionSeparator)
            }
        }
        val isArchivePath = path.isArchivePath
        menu.findItem(R.id.action_copy)
            .setTitle(if (isArchivePath) R.string.file_item_action_extract else R.string.copy)
        // Pinchy: a GitHub drive can't delete, move or rename yet.
        // menu.findItem(R.id.action_delete).isVisible = !isReadOnly
        // menu.findItem(R.id.action_rename).isVisible = !isReadOnly
        val canChange = !isReadOnly && !path.isGitHubPath
        menu.findItem(R.id.action_cut).isVisible = !hasPickOptions && canChange
        menu.findItem(R.id.action_delete).isVisible = canChange
        menu.findItem(R.id.action_rename).isVisible = canChange
        menu.findItem(R.id.action_extract).isVisible = file.isArchiveFile
        // menu.findItem(R.id.action_archive).isVisible = !isArchivePath
        menu.findItem(R.id.action_archive).isVisible = !isArchivePath && !path.isGitHubPath
        menu.findItem(R.id.action_add_bookmark).isVisible = isDirectory
        holder.popupMenu.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_open_with -> {
                    listener.openFileWith(file)
                    true
                }
                R.id.action_cut -> {
                    listener.cutFile(file)
                    true
                }
                R.id.action_copy -> {
                    listener.copyFile(file)
                    true
                }
                R.id.action_delete -> {
                    listener.confirmDeleteFile(file)
                    true
                }
                R.id.action_rename -> {
                    listener.showRenameFileDialog(file)
                    true
                }
                R.id.action_extract -> {
                    listener.extractFile(file)
                    true
                }
                R.id.action_archive -> {
                    listener.showCreateArchiveDialog(file)
                    true
                }
                R.id.action_share -> {
                    listener.shareFile(file)
                    true
                }
                R.id.action_copy_path -> {
                    listener.copyPath(file)
                    true
                }
                R.id.action_add_bookmark -> {
                    listener.addBookmark(file)
                    true
                }
                R.id.action_create_shortcut -> {
                    listener.createShortcut(file)
                    true
                }
                R.id.action_properties -> {
                    listener.showPropertiesDialog(file)
                    true
                }
                else -> false
            }
        }
    }

    override fun getPopupText(view: View, position: Int): CharSequence {
        val file = getItem(position)
        return when (sortOptions.by) {
            FileSortOptions.By.NAME -> file.name.take(1).uppercase(Locale.getDefault())
            FileSortOptions.By.TYPE -> file.extension.uppercase(Locale.getDefault())
            FileSortOptions.By.SIZE -> file.attributes.fileSize.formatHumanReadable(view.context)
            FileSortOptions.By.LAST_MODIFIED ->
                file.attributes.lastModifiedTime().toInstant().formatShort(view.context)
        }
    }

    override val isAnimationEnabled: Boolean
        get() = Settings.FILE_LIST_ANIMATION.valueCompat

    companion object {
        private val PAYLOAD_STATE_CHANGED = Any()
        private val PAYLOAD_RELOAD = Any()

        private val CALLBACK = object : DiffUtil.ItemCallback<FileItem>() {
            override fun areItemsTheSame(oldItem: FileItem, newItem: FileItem): Boolean =
                oldItem.path == newItem.path

            override fun areContentsTheSame(oldItem: FileItem, newItem: FileItem): Boolean =
                oldItem == newItem
        }
    }

    class ViewHolder private constructor(
        root: View,
        val itemLayout: CheckableForegroundLinearLayout,
        val iconLayout: View,
        val iconImage: ImageView,
        val directoryThumbnailImage: ImageView?,
        val thumbnailOutlineView: View?,
        val thumbnailIconImage: ImageView?,
        val thumbnailImage: ImageView,
        val appIconBadgeImage: ImageView,
        val badgeImage: ImageView,
        val nameText: TextView,
        val descriptionText: TextView?,
        val menuButton: ImageButton
    ) : RecyclerView.ViewHolder(root) {
        constructor(binding: FileItemListBinding) : this(
            binding.root,
            binding.itemLayout,
            binding.iconLayout,
            binding.iconImage,
            null,
            null,
            null,
            binding.thumbnailImage,
            binding.appIconBadgeImage,
            binding.badgeImage,
            binding.nameText,
            binding.descriptionText,
            binding.menuButton
        )

        constructor(binding: FileItemGridBinding) : this(
            binding.root,
            binding.itemLayout,
            binding.iconLayout,
            binding.iconImage,
            binding.directoryThumbnailImage,
            binding.thumbnailOutlineView,
            binding.thumbnailIconImage,
            binding.thumbnailImage,
            binding.appIconBadgeImage,
            binding.badgeImage,
            binding.nameText,
            null,
            binding.menuButton
        )

        lateinit var popupMenu: PopupMenu

        // Capture unscaled sizes once; never compound zoom on recycled holders.
        private val iconViews = buildList {
            val icons = iconLayout as ViewGroup
            add(ZoomView(icons))
            icons.children.forEach { add(ZoomView(it)) }
        }
        private val gridMenu = if (thumbnailIconImage != null) ZoomView(menuButton) else null
        private val nameTextSize = nameText.textSize
        private val descriptionTextSize = descriptionText?.textSize
        private val nameTextStyle = nameText.typeface?.style ?: android.graphics.Typeface.NORMAL
        private val descriptionTextStyle = descriptionText?.typeface?.style ?: android.graphics.Typeface.NORMAL
        private var appliedTextFont: FileTextFont? = null
        private var appliedTextScale = Float.NaN
        private val density = itemLayout.resources.displayMetrics.density
        private val folderAreaHeight = itemLayout.resources.getDimensionPixelSize(
            R.dimen.tight_list_folder_area_height
        )
        private var appliedZoom = Float.NaN
        private var appliedCell = Float.NaN
        private var appliedFolder = false

        fun applyTextScale(userScale: Float, font: FileTextFont, zoom: Float, cell: Float) {
            val scale = userScale * if (thumbnailIconImage == null) {
                targetScale(40f * FileGallerySizing.clampListZoom(zoom), listTargets)
            } else {
                targetScale(cell - 2f * FileGallerySizing.gutterDp(cell), gridTargets)
            }
            if (appliedTextScale == scale && appliedTextFont == font) return
            if (appliedTextFont != font) {
                nameText.typeface = font.typeface(nameText.context, nameTextStyle)
                descriptionText?.let { it.typeface = font.typeface(it.context, descriptionTextStyle) }
                appliedTextFont = font
            }
            appliedTextScale = scale
            nameText.setTextSize(TypedValue.COMPLEX_UNIT_PX, nameTextSize * scale)
            descriptionText?.let { text ->
                text.setTextSize(TypedValue.COMPLEX_UNIT_PX, descriptionTextSize!! * scale)
            }
        }

        fun applyZoom(zoom: Float, gridCellDp: Float, isDirectory: Boolean) {
            if (thumbnailIconImage == null) {
                if (appliedZoom == zoom && appliedFolder == isDirectory) return
                appliedZoom = zoom
                appliedFolder = isDirectory
                // Enlarge the preview only. Typography is handled by applyTextScale().
                val listZoom = FileGallerySizing.clampListZoom(zoom)
                iconViews.forEachIndexed { index, zoomView ->
                    // Only shorten folder rows. Media still need the 40dp thumbnail plus padding.
                    zoomView.apply(listZoom, if (index == 0 && isDirectory) folderAreaHeight else null)
                }
                return
            }
            if (appliedCell == gridCellDp) return
            appliedCell = gridCellDp
            // The preview is a square with match_parent width. Its measured cell width
            // drives caption line count, gutters and inset controls and text size.
            val gutter = (FileGallerySizing.gutterDp(gridCellDp) * density).roundToInt()
            val previewFrame = thumbnailImage.parent as View
            previewFrame.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginStart = gutter
                marginEnd = gutter
                topMargin = gutter
            }
            nameText.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginStart = gutter
                marginEnd = gutter
                topMargin = (gutter / 2).coerceAtLeast(1)
                bottomMargin = gutter
            }
            val lines = FileGallerySizing.captionLines(gridCellDp)
            nameText.minLines = lines
            nameText.maxLines = lines
            val inset = (FileGallerySizing.iconInsetDp(gridCellDp) * density).roundToInt()
            thumbnailIconImage.setPadding(inset, inset, inset, inset)
            val overlay = FileGallerySizing.overlayScale(gridCellDp)
            iconViews.forEach { it.apply(overlay) }
            gridMenu?.apply(overlay)
        }
    }

    // Pinchy
    private class ZoomView(private val view: View) {
        private val width = view.layoutParams.width
        private val height = view.layoutParams.height
        private val padding = view.paddingStart
        private val topMargin = (view.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0

        fun apply(zoom: Float, heightOverride: Int? = null) {
            view.updateLayoutParams {
                // Negative values are MATCH_PARENT and WRAP_CONTENT, which stay as they are.
                if (this@ZoomView.width > 0) {
                    width = (this@ZoomView.width * zoom).roundToInt()
                }
                if (this@ZoomView.height > 0) {
                    height = ((heightOverride ?: this@ZoomView.height) * zoom).roundToInt()
                }
                // Only negative margins: those are the text overlap.
                if (this is ViewGroup.MarginLayoutParams && this@ZoomView.topMargin < 0) {
                    this.topMargin = (this@ZoomView.topMargin * zoom).roundToInt()
                }
            }
            if (padding > 0) {
                val zoomedPadding = (padding * zoom).roundToInt()
                view.setPadding(zoomedPadding, zoomedPadding, zoomedPadding, zoomedPadding)
            }
        }
    }

    interface Listener {
        fun clearSelectedFiles()
        fun selectFile(file: FileItem, selected: Boolean)
        fun selectFiles(files: FileItemSet, selected: Boolean)
        fun openFile(file: FileItem)
        fun openFileWith(file: FileItem)
        fun cutFile(file: FileItem)
        fun copyFile(file: FileItem)
        fun confirmDeleteFile(file: FileItem)
        fun showRenameFileDialog(file: FileItem)
        fun extractFile(file: FileItem)
        fun showCreateArchiveDialog(file: FileItem)
        fun shareFile(file: FileItem)
        fun copyPath(file: FileItem)
        fun addBookmark(file: FileItem)
        fun createShortcut(file: FileItem)
        fun showPropertiesDialog(file: FileItem)
    }
}

private val listTargets = floatArrayOf(24f, .92f, 40f, 1f, 64f, 1.125f, 96f, 1.25f, 160f, 1.5f)
private val gridTargets = floatArrayOf(64f, .92f, 96f, 1f, 144f, 1.167f, 208f, 1.333f, 320f, 1.5f)

private fun targetScale(width: Float, targets: FloatArray): Float {
    if (width <= targets[0]) return targets[1]
    for (i in 2 until targets.size step 2) {
        if (width <= targets[i]) {
            val t = (width - targets[i - 2]) / (targets[i] - targets[i - 2])
            return targets[i - 1] + t * (targets[i + 1] - targets[i - 1])
        }
    }
    return targets.last()
}
