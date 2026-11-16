package io.maestra.mobile_sdk.models.operation

import io.maestra.mobile_sdk.WireProtocol
import io.maestra.mobile_sdk.models.operation.adapters.IdsAdapter
import com.google.gson.annotations.JsonAdapter
import androidx.core.util.Pair as AndroidXPair

@JsonAdapter(IdsAdapter::class)
public class Ids(public val ids: Map<String, String?>) {

    private companion object {

        private const val MAESTRA_ID_KEY = WireProtocol.IDS_PLATFORM_ID_KEY
    }

    public constructor(vararg pairs: Pair<String, String?>) : this(pairs.toMap())

    public constructor(
        vararg pairs: AndroidXPair<String, String?>
    ) : this(*pairs.mapNotNull { pair -> pair.first?.let { Pair(it, pair.second) } }.toTypedArray())

    public constructor(
        maestraId: Int,
        ids: Map<String, String?>
    ) : this(HashMap<String, String?>(ids).apply { this[MAESTRA_ID_KEY] = "$maestraId" })

    public constructor(
        maestraId: Int,
        vararg pairs: Pair<String, String?>
    ) : this(HashMap<String, String?>(pairs.toMap()).apply { this[MAESTRA_ID_KEY] = "$maestraId" })

    public constructor(
        maestraId: Int,
        vararg pairs: AndroidXPair<String, String?>
    ) : this(
        maestraId = maestraId,
        *pairs.mapNotNull { pair -> pair.first?.let { Pair(it, pair.second) } }.toTypedArray()
    )

    override fun toString(): String = "Ids(ids=$ids)"
}
