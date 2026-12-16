package br.com.saqz.groups.application.read

interface GroupReadRepository {
    fun find(key: GroupReadKey): GroupReadSnapshot?

    /** Só o detalhe do grupo precisa das pendências de ficha. Leituras de autorização não as calculam. */
    fun findForDisplay(key: GroupReadKey): GroupReadSnapshot? = find(key)
}
