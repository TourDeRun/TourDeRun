package com.tourderun.core.data.card

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.tourderun.core.data.Loaded
import com.tourderun.core.data.firestore.batchOf
import com.tourderun.core.data.session.SessionRepository
import com.tourderun.core.data.session.teamId
import com.tourderun.core.data.session.uid
import com.tourderun.core.data.team.MyTeamSource
import com.tourderun.core.di.ApplicationScope
import com.tourderun.domain.route.routeFor
import dagger.Lazy
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 가진 카드 첫 값 → 서울 카드를 채울지 판단할 수 있는 값. 판단할 수 없으면 null.
 *
 * 서버가 확인한 값([Loaded.Ready]이고 캐시가 아님)일 때만 가진 카드 ID를 돌려준다. 캐시 값은 다른 기기에서 받은 서울 카드가
 * 아직 안 들어왔을 수 있고, 그 상태로 쓰면 첫 획득 기록이 덮어써진다. 실패도 null(쓰지 않음).
 */
internal fun ownedIdsForBackfill(owned: Loaded<List<OwnedCard>>?): Set<String>? = when (owned) {
    is Loaded.Ready -> if (owned.isFromCache) null else owned.value.mapTo(mutableSetOf()) { it.cityId }
    else -> null
}

/**
 * 팀이 있는데 서울 카드가 없는 기존 계정(#111 전에 팀에 들어온 계정)에 서울 카드를 한 번 채운다 (EXT-01).
 * 새로 팀을 만들거나 참여하면 그 배치가 서울 카드를 같이 쓰므로 여기서는 할 일이 없다.
 *
 * - 로그인 uid·teamId가 정해지면 내 팀(이름)과 **서버에서 읽은 가진 카드**를 기다린 뒤 판단한다([ownedIdsForBackfill]).
 * - 쓰기는 `users/{uid}` set merge `cards.seoul` 하나([seoulCardBackfillWrite]). 다른 카드는 그대로 남는다.
 *   오프라인 대기 쓰기라 기다리지 않는다.
 * - 같은 (uid, teamId)로는 한 번만 판단한다. 앱을 다시 켜면 다시 보지만, 이미 서울 카드가 있으면 쓰지 않는다.
 * - Firestore는 처음 쓸 때 꺼낸다([Lazy]). [start]는 홈(스테이지 클리어 연출)이 부른다.
 */
@Singleton
class SeoulCardBackfill @Inject constructor(
    private val session: SessionRepository,
    private val myTeamSource: MyTeamSource,
    private val cards: CardRepository,
    private val firestore: Lazy<FirebaseFirestore>,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)

    /** 앱이 켜져 있는 동안 한 번만 시작한다. 두 번째부터는 아무것도 하지 않는다. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        appScope.launch {
            session.state
                .map { state -> state.uid?.let { uid -> state.teamId?.let { teamId -> uid to teamId } } }
                .distinctUntilChanged()
                .collectLatest { key ->
                    val (uid, teamId) = key ?: return@collectLatest
                    backfill(uid, teamId)
                }
        }
    }

    private suspend fun backfill(uid: String, teamId: String) {
        val team = myTeamSource.observeMyTeam().firstOrNull { it?.standing?.teamId == teamId } ?: return
        val owned = cards.observeOwned(uid)
            .firstOrNull { it is Loaded.Failed || (it is Loaded.Ready && !it.isFromCache) }
        val ownedIds = ownedIdsForBackfill(owned) ?: return
        val write = seoulCardBackfillWrite(uid, ownedIds, team.standing.name, routeFor(team.season)) ?: return
        try {
            firestore.get().batchOf(listOf(write)).commit()
                .addOnFailureListener { e -> Log.w(TAG, "서울 카드 채우기 실패", e) }
            Log.i(TAG, "서울 카드가 없어 채움")
        } catch (e: Exception) {
            // 배치를 시작하지 못함(잘못된 경로 등). 다음에 앱을 켜면 다시 본다
            Log.w(TAG, "서울 카드 채우기 시작 실패", e)
        }
    }

    private companion object {
        const val TAG = "TDR/card"
    }
}
