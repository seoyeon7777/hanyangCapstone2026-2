package com.example.capstone.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.List;

/** 서버의 옷 치수표를 상세 화면에 그릴 줄 목록으로 바꾼다 */
public class SizeTableTest {

    @Test
    public void keepsSizeAndPartOrder() throws JSONException {
        List<String[]> rows = RecommendApi.sizeTableRows(new JSONObject(
                "{\"sizes\":[\"S\",\"M\",\"L\"],\"rows\":[{\"name\":\"허리둘레\",\"values\":[11,12,13]},"
                        + "{\"name\":\"총장\",\"values\":[21,22.5,23]}]}"));

        assertEquals(3, rows.size());
        assertArrayEquals(new String[]{"부위", "S", "M", "L"}, rows.get(0));
        assertArrayEquals(new String[]{"허리둘레", "11", "12", "13"}, rows.get(1));
        assertArrayEquals(new String[]{"총장", "21", "22.5", "23"}, rows.get(2));
    }

    @Test
    public void missingOrBrokenTableShowsNothing() throws JSONException {
        assertTrue(RecommendApi.sizeTableRows(null).isEmpty());
        assertTrue(RecommendApi.sizeTableRows(new JSONObject("{}")).isEmpty());
        assertTrue(RecommendApi.sizeTableRows(new JSONObject(
                "{\"sizes\":[\"S\",\"M\"],\"rows\":[{\"name\":\"총장\",\"values\":[21]}]}")).isEmpty());
    }

    @Test
    public void cartLineKeepsTable() {
        Product product = new Product(9301, "브랜드", "상품", 10000);
        product.setSizeTable(java.util.Collections.singletonList(new String[]{"부위", "S"}));

        assertEquals(1, product.copyForCart(1L, "S", "", 1, true).getSizeTable().size());
    }
}
