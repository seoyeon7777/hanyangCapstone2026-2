package com.example.capstone.mypage;

import android.content.Context;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.example.capstone.R;
import com.example.capstone.data.DummyData;
import com.example.capstone.data.MyPageStore;
import com.example.capstone.data.Product;
import com.example.capstone.data.ProductImages;
import com.example.capstone.data.RecommendApi;

/**
 * 주문 목록·주문 상세·취소/반품·리뷰 작성 카드의 상품 사진.
 * 사진 주소는 서버 주소가 바뀔 수 있어 주문에 저장하지 않고, 주문의 서버 상품 번호로 지금 상품 목록에서 찾는다.
 * 못 찾으면(서버가 꺼졌거나 지금은 없는 상품) 글자 칸을 그대로 둔다.
 */
final class OrderPhoto {

    private OrderPhoto() {
    }

    static void bind(Context context, View root, MyPageStore.Order order) {
        TextView label = root.findViewById(R.id.textOrderPhoto);
        ImageView image = root.findViewById(R.id.imgOrderPhoto);
        if (label == null || image == null || order == null
                || order.serverProductId == null || order.serverProductId.isEmpty()) {
            return;
        }
        if (show(label, image, order.serverProductId)) {
            return;
        }
        // 상품 목록을 아직 받지 않았으면 받은 뒤에 보여 준다
        RecommendApi.loadCatalog(context.getApplicationContext(),
                () -> show(label, image, order.serverProductId));
    }

    private static boolean show(TextView label, ImageView image, String serverId) {
        for (Product product : DummyData.getProducts()) {
            if (product.isFromServer() && serverId.equals(product.getServerId())) {
                ProductImages.bind((View) label.getParent(), label, image, product);
                return true;
            }
        }
        return false;
    }
}
