package de.shyim.idea1password.dict

class VaultListItem(val id: String, val title: String, val vaultName: String) {
    val rowText: String get() = "$title ($vaultName)"
}