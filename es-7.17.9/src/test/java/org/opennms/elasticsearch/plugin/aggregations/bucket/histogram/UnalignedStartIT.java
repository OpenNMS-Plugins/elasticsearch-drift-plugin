/*******************************************************************************
 * This file is part of OpenNMS(R).
 *
 * Copyright (C) 2026 The OpenNMS Group, Inc.
 * OpenNMS(R) is Copyright (C) 1999-2026 The OpenNMS Group, Inc.
 *
 * OpenNMS(R) is a registered trademark of The OpenNMS Group, Inc.
 *
 * OpenNMS(R) is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License,
 * or (at your option) any later version.
 *
 * OpenNMS(R) is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with OpenNMS(R).  If not, see:
 *      http://www.gnu.org/licenses/
 *
 * For more information contact:
 *     OpenNMS(R) Licensing <license@opennms.org>
 *     http://www.opennms.org/
 *     http://www.opennms.com/
 *******************************************************************************/

package org.opennms.elasticsearch.plugin.aggregations.bucket.histogram;

import static org.elasticsearch.test.hamcrest.ElasticsearchAssertions.assertSearchResponse;
import static org.elasticsearch.xcontent.XContentFactory.jsonBuilder;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.notNullValue;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.plugins.Plugin;
import org.elasticsearch.search.aggregations.BucketOrder;
import org.elasticsearch.search.aggregations.bucket.histogram.DateHistogramInterval;
import org.elasticsearch.search.aggregations.bucket.histogram.Histogram;
import org.elasticsearch.test.ESIntegTestCase;
import org.joda.time.DateTime;
import org.joda.time.DateTimeZone;
import org.junit.Test;
import org.opennms.elasticsearch.plugin.DriftPlugin;

/**
 * Regression tests for start values that are not a multiple of the interval:
 * all buckets must stay on the start-aligned grid instead of drifting back to
 * the epoch-aligned grid after the first bucket.
 */
@ESIntegTestCase.SuiteScopeTestCase
public class UnalignedStartIT extends ESIntegTestCase {

    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Arrays.asList(DriftPlugin.class);
    }

    protected Collection<Class<? extends Plugin>> transportClientPlugins() {
        return Arrays.asList(DriftPlugin.class);
    }

    @Override
    public void setupSuiteScopeCluster() throws Exception {
        createIndex("idx", "idx_hours");
        indexRandom(true,
                client().prepareIndex("idx", "type").setSource(jsonBuilder()
                        .startObject()
                        .field("value", 1000)
                        .field("start", new DateTime(1_000_000L, DateTimeZone.UTC))
                        .field("end", new DateTime(2_000_000L, DateTimeZone.UTC))
                        .endObject()),
                client().prepareIndex("idx_hours", "type").setSource(jsonBuilder()
                        .startObject()
                        .field("value", 1080)
                        .field("start", new DateTime(2018, 2, 12, 10, 0, DateTimeZone.UTC))
                        .field("end", new DateTime(2018, 2, 12, 13, 0, DateTimeZone.UTC))
                        .endObject()));
        ensureSearchable();
    }

    @Test
    public void testSeriesStaysOnStartAlignedGrid() {
        SearchResponse response = client().prepareSearch("idx")
                .setSize(0)
                .addAggregation(new ProportionalSumAggregationBuilder("histo")
                        .fields(Arrays.asList("start", "end", "value"))
                        .interval(300_000)
                        .start(1_077_000L)
                        .end(2_000_000L)
                        .order(BucketOrder.key(true)))
                .execute().actionGet();

        assertSearchResponse(response);

        Histogram histo = response.getAggregations().get("histo");
        assertThat(histo, notNullValue());
        List<? extends HistogramBucketWithValue> buckets = (List<? extends HistogramBucketWithValue>) histo.getBuckets();

        long[] keys = {1_077_000, 1_377_000, 1_677_000, 1_977_000};
        double[] values = {300, 300, 300, 23};
        assertThat(buckets.size(), equalTo(keys.length));
        for (int i = 0; i < keys.length; i++) {
            assertThat(buckets.get(i).getKey(), equalTo(new DateTime(keys[i], DateTimeZone.UTC)));
            assertThat(buckets.get(i).getDocCount(), equalTo(1L));
            assertThat(buckets.get(i).getValue(), closeTo(values[i], 0.01));
        }
    }

    @Test
    public void testSingleBucketTotalCoversWholeWindow() {
        // interval == window length, as issued by RawFlowQueryService.getTotalBytesFrom()
        SearchResponse response = client().prepareSearch("idx")
                .setSize(0)
                .addAggregation(new ProportionalSumAggregationBuilder("histo")
                        .fields(Arrays.asList("start", "end", "value"))
                        .interval(923_000)
                        .start(1_077_000L)
                        .end(1_999_999L)
                        .order(BucketOrder.key(true)))
                .execute().actionGet();

        assertSearchResponse(response);

        Histogram histo = response.getAggregations().get("histo");
        assertThat(histo, notNullValue());
        List<? extends HistogramBucketWithValue> buckets = (List<? extends HistogramBucketWithValue>) histo.getBuckets();

        assertThat(buckets.size(), equalTo(1));
        assertThat(buckets.get(0).getKey(), equalTo(new DateTime(1_077_000L, DateTimeZone.UTC)));
        assertThat(buckets.get(0).getDocCount(), equalTo(1L));
        assertThat(buckets.get(0).getValue(), closeTo(923.0, 0.01));
    }

    @Test
    public void testCalendarIntervalStaysOnStartAlignedGrid() {
        SearchResponse response = client().prepareSearch("idx_hours")
                .setSize(0)
                .addAggregation(new ProportionalSumAggregationBuilder("histo")
                        .fields(Arrays.asList("start", "end", "value"))
                        .dateHistogramInterval(DateHistogramInterval.HOUR)
                        .start(new DateTime(2018, 2, 12, 10, 10, DateTimeZone.UTC).getMillis())
                        .end(new DateTime(2018, 2, 12, 13, 0, DateTimeZone.UTC).getMillis())
                        .order(BucketOrder.key(true)))
                .execute().actionGet();

        assertSearchResponse(response);

        Histogram histo = response.getAggregations().get("histo");
        assertThat(histo, notNullValue());
        List<? extends HistogramBucketWithValue> buckets = (List<? extends HistogramBucketWithValue>) histo.getBuckets();

        DateTime[] keys = {
                new DateTime(2018, 2, 12, 10, 10, DateTimeZone.UTC),
                new DateTime(2018, 2, 12, 11, 10, DateTimeZone.UTC),
                new DateTime(2018, 2, 12, 12, 10, DateTimeZone.UTC)
        };
        double[] values = {360, 360, 300};
        assertThat(buckets.size(), equalTo(keys.length));
        for (int i = 0; i < keys.length; i++) {
            assertThat(buckets.get(i).getKey(), equalTo(keys[i]));
            assertThat(buckets.get(i).getDocCount(), equalTo(1L));
            assertThat(buckets.get(i).getValue(), closeTo(values[i], 0.01));
        }
    }
}
