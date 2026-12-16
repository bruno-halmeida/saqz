package br.com.saqz.androidapp

import br.com.saqz.composeapp.GroupPhotoRuntimeDependencies
import br.com.saqz.groups.domain.attendance.share.AttendanceShareImage
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceSharePort
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceShareResult
import br.com.saqz.groups.domain.photo.GroupPhotoCrop
import br.com.saqz.groups.domain.photo.GroupPhotoEncoderPort
import br.com.saqz.groups.domain.photo.GroupPhotoEncodingResult
import br.com.saqz.groups.domain.photo.GroupPhotoPreviewPort
import br.com.saqz.groups.domain.photo.GroupPhotoSelectionPort
import br.com.saqz.groups.domain.photo.GroupPhotoSelectionResult
import br.com.saqz.groups.model.ExpenseDraft
import br.com.saqz.groups.model.GameEditorDraft
import br.com.saqz.groups.model.GroupDraftKey
import br.com.saqz.groups.model.GroupSetupDraft
import br.com.saqz.groups.model.MonthlyChargeDraft
import br.com.saqz.groups.port.ExpenseDraftReadResult
import br.com.saqz.groups.port.ExpenseDraftStorePort
import br.com.saqz.groups.port.ExpenseDraftWriteResult
import br.com.saqz.groups.port.GameDraftReadResult
import br.com.saqz.groups.port.GameDraftStorePort
import br.com.saqz.groups.port.GameDraftWriteResult
import br.com.saqz.groups.port.GroupDraftReadResult
import br.com.saqz.groups.port.GroupDraftStorePort
import br.com.saqz.groups.port.GroupDraftWriteResult
import br.com.saqz.groups.port.MonthlyChargeDraftStorePort
import br.com.saqz.groups.port.MonthlyDraftReadResult
import br.com.saqz.groups.port.MonthlyDraftWriteResult

internal val lifecycleGroupPhotos = GroupPhotoRuntimeDependencies(
    selection = object : GroupPhotoSelectionPort {
        override suspend fun chooseCamera() = GroupPhotoSelectionResult.Failed
        override suspend fun chooseLibrary() = GroupPhotoSelectionResult.Failed
        override fun cleanup(source: String) = Unit
    },
    encoder = object : GroupPhotoEncoderPort {
        override suspend fun encode(source: String, crop: GroupPhotoCrop) = GroupPhotoEncodingResult.Failed
        override fun cancel(source: String) = Unit
    },
    previews = GroupPhotoPreviewPort { null },
)

internal object LifecycleAttendanceSharePort : NativeAttendanceSharePort {
    override fun shareLink(url: String, done: (NativeAttendanceShareResult) -> Unit) {
        done(NativeAttendanceShareResult.Success)
    }

    override fun shareImage(image: AttendanceShareImage, done: (NativeAttendanceShareResult) -> Unit) {
        done(NativeAttendanceShareResult.Success)
    }

    override fun shareJpeg(bytes: ByteArray, fileName: String, caption: String, done: (NativeAttendanceShareResult) -> Unit) {
        done(NativeAttendanceShareResult.Success)
    }

    override fun shareFile(fileName: String, mimeType: String, content: String, done: (NativeAttendanceShareResult) -> Unit) {
        done(NativeAttendanceShareResult.Success)
    }
}

internal object LifecycleGroupDraftStore : GroupDraftStorePort {
    override fun read(key: GroupDraftKey, done: (GroupDraftReadResult) -> Unit) = done(GroupDraftReadResult.Success(null))
    override fun write(draft: GroupSetupDraft, done: (GroupDraftWriteResult) -> Unit) = done(GroupDraftWriteResult.Success)
    override fun clear(key: GroupDraftKey, commandKey: String, done: (GroupDraftWriteResult) -> Unit) = done(GroupDraftWriteResult.Success)
}

internal object LifecycleGameDraftStore : GameDraftStorePort {
    override fun read(groupId: String, resourceId: String?, done: (GameDraftReadResult) -> Unit) = done(GameDraftReadResult.Success(null))
    override fun write(draft: GameEditorDraft, done: (GameDraftWriteResult) -> Unit) = done(GameDraftWriteResult.Success)
    override fun clear(groupId: String, resourceId: String?, commandKey: String, done: (GameDraftWriteResult) -> Unit) = done(GameDraftWriteResult.Success)
}

internal object LifecycleMonthlyChargeDraftStore : MonthlyChargeDraftStorePort {
    override fun read(groupId: String, done: (MonthlyDraftReadResult) -> Unit) = done(MonthlyDraftReadResult.Success(null))
    override fun write(draft: MonthlyChargeDraft, done: (MonthlyDraftWriteResult) -> Unit) = done(MonthlyDraftWriteResult.Success)
    override fun clear(groupId: String, commandKey: String, done: (MonthlyDraftWriteResult) -> Unit) = done(MonthlyDraftWriteResult.Success)
}

internal object LifecycleExpenseDraftStore : ExpenseDraftStorePort {
    override fun read(groupId: String, expenseId: String?, done: (ExpenseDraftReadResult) -> Unit) = done(ExpenseDraftReadResult.Success(null))
    override fun write(draft: ExpenseDraft, done: (ExpenseDraftWriteResult) -> Unit) = done(ExpenseDraftWriteResult.Success)
    override fun clear(groupId: String, expenseId: String?, commandKey: String, done: (ExpenseDraftWriteResult) -> Unit) = done(ExpenseDraftWriteResult.Success)
}
