package com.momobook.data

/**
 * Statement convention (what you see on a bank/MoMo statement):
 *  CR = credit = money IN to your wallet, DR = debit = money OUT of your wallet.
 */
enum class Direction { DR, CR }

enum class Kind { RECEIVED, DEPOSIT, PAYMENT, SENT, WITHDRAW, OTHER }

/** A notice that states the fee of a later transaction (MTN "requested a withdrawal"). Not itself a transaction. */
data class FeeNotice(val agent: String, val amount: Long, val fee: Long, val txnId: String)

/** Result of parsing a single SMS body. Amounts are in minor units (×100) of [currency]. */
data class ParsedTxn(
    val txnId: String,
    val direction: Direction,
    val kind: Kind,
    val amount: Long,
    val fee: Long,
    val balance: Long?,
    val counterparty: String,
    val phone: String?,
    val reason: String?,
    val occurredAt: Long?,
    /** Provider spec id, e.g. "ug.mtn" (see assets/providers). */
    val provider: String,
    /** ISO 4217 code, e.g. "UGX". */
    val currency: String,
    /** Bank account digits shown in the SMS (e.g. "260" from "A/C **260"). */
    val account: String? = null,
    /**
     * A bare bank alert (no reference, no time) that may repeat a confirmation SMS for the same
     * transaction. The journal drops it when a matching confirmed entry exists.
     */
    val alert: Boolean = false,
)

/** Where a parsed transaction came from. smsId is null for pasted / just-received messages. */
data class SmsRef(
    val smsId: Long?,
    val threadId: Long?,
    val address: String?,
    val body: String,
    val date: Long,
    /** SIM subscription the SMS arrived on. Each SIM has its own MoMo wallet. */
    val simId: String? = null,
)

/** A journal row as persisted locally. The SMS body is copied so history survives SMS deletion. */
data class Entry(
    val id: Long,
    val txnId: String,
    val direction: Direction,
    val kind: Kind,
    val amount: Long,
    val fee: Long,
    val balance: Long?,
    val counterparty: String,
    val phone: String?,
    val reason: String?,
    val category: String,
    val occurredAt: Long,
    val smsId: Long?,
    val threadId: Long?,
    val smsAddress: String?,
    val smsBody: String,
    val importedAt: Long,
    /** Wallet key, see [com.momobook.data.sms.Providers.walletKey]. MTN Uganda: SIM subscription id, "" when unknown. */
    val wallet: String,
    /** ISO 4217 code. Amounts, fee and balance are in its minor units (×100). */
    val currency: String,
    /** Provider spec id, e.g. "ug.mtn". */
    val provider: String,
    /** Money the SMS doesn't mention but the balance shows is gone, see [Analytics.withLikelyCharges]. Not stored. */
    val likelyCharge: Long = 0,
) {
    val isIn: Boolean get() = direction == Direction.CR

    /** Total effect on the wallet: amount plus fee for outflows, amount for inflows. */
    val outTotal: Long get() = if (isIn) 0 else amount + fee
    val inTotal: Long get() = if (isIn) amount else 0
    /** The stated fee and the likely charge. */
    val allFees: Long get() = fee + likelyCharge
    val displayName: String = Categorizer.displayName(counterparty)

    /** The id as the SMS shows it, without the provider scope ("ug.mtn/45000000101" → "45000000101"). */
    val displayId: String get() = txnId.substringAfter('/')
}
