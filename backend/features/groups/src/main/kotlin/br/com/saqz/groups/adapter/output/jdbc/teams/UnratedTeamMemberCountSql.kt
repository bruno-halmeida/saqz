package br.com.saqz.groups.adapter.output.jdbc.teams

/**
 * SORT-001. Os mesmos membros ativos de JdbcTeamsRepository.members. Uma ficha limpa ou
 * que só tem ajuste automático continua sem notas. Não há uma consulta por grupo na Home.
 * Requer os aliases groups, memberships (do usuário) e o parâmetro :actor.
 */
internal const val UNRATED_TEAM_MEMBER_COUNT_SQL = """
    CASE WHEN groups.modality = 'COURT_VOLLEYBALL'
              AND (groups.owner_user_id = :actor OR memberships.role = 'ADMIN')
         THEN (
             SELECT count(*)::integer
             FROM group_memberships members
             LEFT JOIN team_skill_cards cards
                ON cards.group_id = members.group_id AND cards.user_id = members.user_id
             WHERE members.group_id = groups.id AND members.active AND cards.attack IS NULL
         )
    END
"""
