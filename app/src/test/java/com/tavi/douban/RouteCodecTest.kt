package com.tavi.douban

import com.tavi.douban.data.Photo
import com.tavi.douban.ui.Route
import com.tavi.douban.ui.RouteCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteCodecTest {
    @Test fun roundTripsAllRouteKinds() {
        val routes = listOf(
            Route.Home,
            Route.SubjectR("book", "2128484"),
            Route.TagR("小说", "S", "book"),
            Route.CreditsR("movie", "1292052", "肖申克的救赎"),
            Route.CelebrityR("1054521", "蒂姆·罗宾斯"),
            Route.ReviewsR("movie", "1292052", "肖申克的救赎"),
            Route.ReviewR("123"),
            Route.InterestsR("book", "2128484", "小王子"),
            Route.PhotosR("celebrity", "", "1054521", "蒂姆·罗宾斯"),
            Route.GroupR("blabla", "豆瓣π组"),
            Route.TopicR("456"),
            Route.Images(listOf(Photo("p1", "https://t/1.jpg", "https://l/1.jpg", 300, 400, "剧照")), 0),
            Route.ForumTopicsR("tv", "1", "剧集"),
            Route.DoulistsR("movie", "1", "肖申克的救赎"),
            Route.DoulistR("9", "豆列"),
        )
        assertEquals(routes, RouteCodec.decode(RouteCodec.encode(routes)))
    }

    @Test fun imagesIndexRoundTrips() {
        val photos = (0 until 5).map { Photo("p$it", "t$it", "l$it", 10, 20) }
        val decoded = RouteCodec.decode(RouteCodec.encode(listOf(Route.Home, Route.Images(photos, 4))))
        val last = decoded.last() as Route.Images
        assertEquals(photos, last.photos)
        assertEquals(4, last.index)
    }

    @Test fun imagesKeepsCurrentPageWhenTruncated() {
        val photos = (0 until 300).map { Photo("p$it", "t$it", "l$it", 10, 20) }
        val decoded = RouteCodec.decode(RouteCodec.encode(listOf(Route.Home, Route.Images(photos, 250))))
        val last = decoded.last() as Route.Images
        assertEquals(200, last.photos.size)
        assertEquals(photos[250], last.photos[last.index])
    }

    @Test fun brokenPayloadFallsBackToEmpty() {
        assertTrue(RouteCodec.decode("not json").isEmpty())
        assertTrue(RouteCodec.decode("""{"stack":[{"k":"nope"}]}""").isEmpty())
    }

    @Test fun imagesWithoutPhotosIsDropped() {
        val decoded = RouteCodec.decode(RouteCodec.encode(listOf(Route.Home, Route.Images(emptyList()))))
        assertEquals(listOf(Route.Home), decoded)
    }
}
