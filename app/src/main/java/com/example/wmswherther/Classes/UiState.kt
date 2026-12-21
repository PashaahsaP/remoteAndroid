package com.example.wmswherther.Classes

sealed class UiState {
    data class MainMenu(
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isTEModeActive: Boolean = false,
        val isThreeDotsActive: Boolean = false,
        val isBackBtnActive: Boolean = false
    ) : UiState()
    data class SearchMenu(
        val isSearchLoopActive: Boolean = false,
        val isBarcodeFieldActive: Boolean = true,
        val isTEModeActive: Boolean = false,
        val isCheckModeActive : Boolean = false,
        val isThreeDotsActive: Boolean = true,
        val isBackBtnActive: Boolean = true,
        val prevState: UiState? = null,
        val searchPattern: String = "Barcode"
    ) : UiState()
    data class IncomeMenu(
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isTEModeActive: Boolean = false,
        val isThreeDotsActive: Boolean = false,
        val isBackBtnActive: Boolean = true,
        val prevState: UiState? = null,
    ) : UiState()
    data class IncomeSessionMenu(
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isBarcodeScanActive: Boolean = true,
        val isTEModeActive: Boolean = false,
        val isTEBtnActive: Boolean = true,
        val isThreeDotsActive: Boolean = true,
        val isBackBtnActive: Boolean = true,
        val prevState: UiState? = null,
    ) : UiState()
    data class MoveMenu(
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isThreeDotsActive: Boolean = false,

        val isBackBtnActive: Boolean = true,
        val isCheckModeActive : Boolean = false,
        val prevState: UiState? = null,
    ) : UiState()
    data class MoveSessionMenu(
        val supplierId: Int? = 0,
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isBarcodeScanActive: Boolean = true,
        val isMovingModeActive: Boolean = false,
        val isThreeDotsActive: Boolean = false,
        val isBackBtnActive: Boolean = true,
        var isEmptyList: Boolean = true,
        val isChecked: Boolean = false,
        val isPinned: Boolean = false,
        val isCheckModeActive : Boolean = true,
        val prevState: UiState? = null,
    ) : UiState()
    data class InventoryMenu(
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isThreeDotsActive: Boolean = false,
        val isBackBtnActive: Boolean = true,
        val isCheckModeActive : Boolean = false,
        val isSupplierModeActive: Boolean = false,
        val prevState: UiState? = null,
    ) : UiState()
    data class InventorySessionMenu(
        val supplierId: Int? = 0,
        val sessionId: String = "",
        val isSupplierModeActive: Boolean = false,
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isBarcodeScanActive: Boolean = true,
        val isThreeDotsActive: Boolean = true,
        val isBackBtnActive: Boolean = true,
        val isTEIsCell: Boolean = false,
        val prevState: UiState? = null,
    ) : UiState()
    data class AssemblyMenu(
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isThreeDotsActive: Boolean = false,
        val isBackBtnActive: Boolean = true,
        val prevState: UiState? = null,
    ) : UiState()
    data class AssemblySessionMenu(
        val supplierId: Int? = 0,
        val sessionId: String = "",
        val isSearchLoopActive: Boolean = true,
        val isBarcodeFieldActive: Boolean = false,
        val isBarcodeScanActive: Boolean = true,
        val isThreeDotsActive: Boolean = true,
        val isBackBtnActive: Boolean = true,
        val prevState: UiState? = null,
    ) : UiState()
    data class OutcomeMenu(
        val isBackBtnActive: Boolean = true,
        val isSearchLoopActive: Boolean = false,
        val isBarcodeFieldActive: Boolean = false,
        val prevState: UiState? = null
    ) : UiState()

    data class OutcomeSessionMenu(
        val isBackBtnActive: Boolean = true,
        val isSearchLoopActive: Boolean = false,
        val isBarcodeFieldActive: Boolean = false,
        val isBarcodeScanActive: Boolean = true,
        val prevState: UiState? = null
    ) : UiState()
}