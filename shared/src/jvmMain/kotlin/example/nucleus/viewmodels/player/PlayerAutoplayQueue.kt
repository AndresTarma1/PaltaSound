package example.nucleus.viewmodels

/**
 * Retira exclusivamente el tramo de sugerencias. Si la pista que suena está
 * dentro de ese tramo, la conserva como pista base para no interrumpir el audio.
 * Reconstruir items evita que shuffle/restauración resuciten sugerencias ocultas.
 */
internal object PlayerAutoplayQueue {
    fun withoutSuggestions(state: PlayerUiState): PlayerUiState {
        val session = state.queueSession
        val start = session.suggestionStart ?: return state
        if (start !in 0..session.order.size) return state

        val retainedOrder = session.order.take(start).toMutableList()
        val playingBase = session.order.getOrNull(state.currentIndex)
        if (state.currentIndex >= start && playingBase != null && playingBase !in retainedOrder) {
            retainedOrder.add(playingBase)
        }
        val retained = retainedOrder.toSet()
        val originalIndices = session.items.indices.filter { it in retained }
        val oldToNew = originalIndices.withIndex().associate { (new, old) -> old to new }
        val newOrder = retainedOrder.mapNotNull(oldToNew::get)
        val currentIndex = playingBase?.let { oldToNew[it] }
            ?.let(newOrder::indexOf)?.takeIf { it >= 0 }
            ?: state.currentIndex.coerceIn(-1, newOrder.lastIndex)
        val updated = session.copy(
            items = originalIndices.map(session.items::get),
            order = newOrder,
            currentIndex = currentIndex,
            suggestionStart = null,
        )
        return state.copy(
            queueSession = updated,
            queue = updated.queueItems(),
            currentIndex = currentIndex,
        )
    }
}
