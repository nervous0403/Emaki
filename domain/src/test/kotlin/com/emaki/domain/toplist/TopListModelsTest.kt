package com.emaki.domain.toplist

import org.junit.Assert.assertEquals
import org.junit.Test

class TopListModelsTest {
    @Test
    fun boardIdEncodesCategoryTensAndPeriodUnits() {
        assertEquals(11, topListBoardId(TopListCategory.GALLERIES, TopListPeriod.ALL_TIME))
        assertEquals(13, topListBoardId(TopListCategory.GALLERIES, TopListPeriod.PAST_MONTH))
        assertEquals(15, topListBoardId(TopListCategory.GALLERIES, TopListPeriod.YESTERDAY))
        assertEquals(21, topListBoardId(TopListCategory.UPLOADERS, TopListPeriod.ALL_TIME))
        assertEquals(75, topListBoardId(TopListCategory.RATING_AND_REVIEWING, TopListPeriod.YESTERDAY))
    }
}
