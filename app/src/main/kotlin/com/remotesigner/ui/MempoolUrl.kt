package com.remotesigner.ui

private const val BASE = "https://mempool.space"

/**
 * Single source of truth for which network strings count as testnet-like.
 * Parsed PSBTs return `"main"` or `"test"`; broadcast persists the explicit
 * variant chosen by the user (`"testnet3"`, `"testnet4"`, `"signet"`).
 * Anything that is not `"main"` is treated as a testnet variant so a future
 * new value can't silently fall into the mainnet path.
 */
fun isMainnet(network: String): Boolean = network == "main"

private fun networkPrefix(network: String): String = when (network) {
    "main" -> ""
    "test", "testnet3" -> "/testnet"
    "testnet4" -> "/testnet4"
    "signet" -> "/signet"
    else -> throw IllegalArgumentException("Unknown network: $network")
}

fun mempoolAddressUrl(address: String, network: String): String {
    return "$BASE${networkPrefix(network)}/address/$address"
}

fun mempoolTxUrl(txid: String, network: String): String {
    return "$BASE${networkPrefix(network)}/tx/$txid"
}

/**
 * Esplora REST API base for [network], e.g. `https://mempool.space/api` (mainnet)
 * or `https://mempool.space/testnet/api`. Shares [networkPrefix] with the
 * explorer links so confirmation polling and the "View on mempool.space" button
 * can never point at different networks.
 */
fun mempoolApiBase(network: String): String {
    return "$BASE${networkPrefix(network)}/api"
}
