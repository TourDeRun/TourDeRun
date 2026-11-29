package com.tourderun.core.ui

import com.tourderun.domain.route.routeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 지역 카드 대표 사진 (EXT-01). */
class RegionPhotosTest {

    @Test fun `시즌 1 경로 8개 도시 모두 대표 사진이 있다`() {
        routeFor(1).cities.forEach { city ->
            assertNotNull("${city.id} 사진 없음", regionPhotoRes(city.id))
        }
    }

    @Test fun `도시마다 다른 사진`() {
        val photos = routeFor(1).cities.map { regionPhotoRes(it.id) }
        assertEquals(photos.size, photos.toSet().size)
    }

    @Test fun `경로에 없는 도시는 사진 없음`() {
        assertNull(regionPhotoRes("jeju"))
    }
}
