package com.example.capstone.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Product {

    private int id;
    private String brand;
    private String name;
    private int price;

    private boolean liked;
    private boolean inCart;
    private int cartQuantity;
    private boolean cartSelected = true;

    // 장바구니에서 고객이 선택한 옵션
    private String selectedSize;
    private String selectedColor;

    // 장바구니 한 줄의 번호 (CartStore가 만든 장바구니용 복사본만 0보다 크다)
    private long cartLineId = 0L;

    // 상품 검색 및 필터용 정보
    private String category;
    private final List<String> colors = new ArrayList<>();
    private final List<String> styles = new ArrayList<>();
    private final List<String> seasons = new ArrayList<>();

    // 추천 서버에서 받은 상품만 채워진다 (DummyData 상품은 빈 문자열)
    private String serverId = "";
    private String reason = "";
    private String imageUrl = "";
    private String description = "";
    private String dataSource = "";
    private boolean newArrival;
    // 옵션에서 고를 색. null이면 앱 공통 색 목록, 빈 목록이면 색상 선택이 없는 상품
    private List<String> optionColors;
    private List<String[]> sizeTable = new ArrayList<>();
    private String bannerSlot = "";
    private float popularity = -1f;

    public Product(int id, String brand, String name, int price) {
        this.id = id;
        this.brand = brand;
        this.name = name;
        this.price = price;

        this.liked = false;
        this.inCart = false;
        this.cartQuantity = 1;
        this.selectedSize = "";
        this.selectedColor = "";
        this.category = "";
    }

    public int getId() {
        return id;
    }

    public String getBrand() {
        return brand;
    }

    public String getName() {
        return name;
    }

    public int getPrice() {
        return price;
    }

    public boolean isLiked() {
        return liked;
    }

    public void setLiked(boolean liked) {
        this.liked = liked;
    }

    public boolean isInCart() {
        return inCart;
    }

    public void setInCart(boolean inCart) {
        this.inCart = inCart;
    }

    public int getCartQuantity() {
        return cartQuantity;
    }

    public void setCartQuantity(int cartQuantity) {
        this.cartQuantity = cartQuantity;
    }

    public boolean isCartSelected() {
        return cartSelected;
    }

    public void setCartSelected(boolean cartSelected) {
        this.cartSelected = cartSelected;
    }

    public String getSelectedSize() {
        return selectedSize;
    }

    public void setSelectedSize(String selectedSize) {
        this.selectedSize = selectedSize;
    }

    public String getSelectedColor() {
        return selectedColor;
    }

    public void setSelectedColor(String selectedColor) {
        this.selectedColor = selectedColor;
    }

    /** "L / NAVY" 모양의 선택 옵션. 고른 옵션이 없으면 빈 문자열 */
    public String getOptionLabel() {
        return optionText(selectedSize, selectedColor);
    }

    /** 사이즈·색상 중 있는 것만 " / "로 잇는다 (색상이 없는 상품은 "M") */
    public static String optionText(String size, String color) {
        boolean hasSize = size != null && !size.isEmpty();
        boolean hasColor = color != null && !color.isEmpty();

        if (hasSize && hasColor) {
            return size + " / " + color;
        }

        return hasSize ? size : hasColor ? color : "";
    }

    public List<String> getOptionColors() {
        return optionColors == null ? null : new ArrayList<>(optionColors);
    }

    /** 상품 상세에 보여 줄 옷 치수표. 첫 줄은 제목 줄("부위", "S", ...). 없으면 빈 목록. 사이즈 추천에는 쓰지 않는다 */
    public List<String[]> getSizeTable() {
        return new ArrayList<>(sizeTable);
    }

    public void setSizeTable(List<String[]> rows) {
        sizeTable = rows == null ? new ArrayList<>() : new ArrayList<>(rows);
    }

    /** 상품 파일에서 홈 배너 사진으로 정한 칸 이름 (outer·new·knit). 없으면 빈 문자열 */
    public String getBannerSlot() {
        return bannerSlot;
    }

    public void setBannerSlot(String slot) {
        bannerSlot = slot == null ? "" : slot;
    }

    public void setOptionColors(List<String> colors) {
        optionColors = colors == null ? null : new ArrayList<>(colors);
    }

    public long getCartLineId() {
        return cartLineId;
    }

    /**
     * 장바구니 한 줄로 쓸 복사본 (CartStore가 부른다).
     * 같은 상품도 옵션이 다르면 줄이 따로 있어야 해서, 상품 정보는 그대로 두고 장바구니 값만 따로 갖는다.
     */
    public Product copyForCart(long lineId, String size, String color, int quantity, boolean selected) {
        Product line = new Product(id, brand, name, price);
        line.setFilterInfo(category,
                colors.toArray(new String[0]), styles.toArray(new String[0]), seasons.toArray(new String[0]));
        line.setServerInfo(serverId, reason);
        line.setImageUrl(imageUrl);
        line.setDescription(description);
        line.setDataSource(dataSource);
        line.setNewArrival(newArrival);
        line.setOptionColors(optionColors);
        line.setSizeTable(sizeTable);
        line.setPopularity(popularity);
        line.liked = liked;
        line.cartLineId = lineId;
        line.inCart = true;
        line.selectedSize = size == null ? "" : size;
        line.selectedColor = color == null ? "" : color;
        line.cartQuantity = quantity;
        line.cartSelected = selected;
        return line;
    }

    /** 장바구니에서 뺀다 (삭제·결제 완료) */
    public void removeFromCart() {
        inCart = false;
        cartQuantity = 1;
        cartSelected = true;
    }

    public String getCategory() {
        return category;
    }

    public List<String> getColors() {
        return new ArrayList<>(colors);
    }

    public List<String> getStyles() {
        return new ArrayList<>(styles);
    }

    public List<String> getSeasons() {
        return new ArrayList<>(seasons);
    }

    public String getServerId() {
        return serverId;
    }

    /** 추천 서버가 붙여 준 추천 이유 문장 */
    public String getReason() {
        return reason;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl == null ? "" : imageUrl;
    }

    /** 상품 설명문 (추천 서버 상품만. 없으면 빈 문자열) */
    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description == null ? "" : description;
    }

    /** 상품 정보의 출처 표시 (DataCredit.SOURCE_ETRI 등. 없으면 빈 문자열) */
    public String getDataSource() {
        return dataSource;
    }

    public void setDataSource(String dataSource) {
        this.dataSource = dataSource == null ? "" : dataSource;
    }

    /** 서버가 신상(is_new)으로 알려 준 상품 */
    public boolean isNewArrival() {
        return newArrival;
    }

    public void setNewArrival(boolean newArrival) {
        this.newArrival = newArrival;
    }

    public float getPopularity() {
        return popularity;
    }

    public void setPopularity(float popularity) {
        this.popularity = popularity;
    }

    public boolean isFromServer() {
        return !serverId.isEmpty();
    }

    // 추천 서버 상품 정보 설정 (RecommendApi가 호출)
    public void setServerInfo(String serverId, String reason) {
        this.serverId = serverId == null ? "" : serverId;
        this.reason = reason == null ? "" : reason;
    }

    /**
     * 서버에서 다시 받은 이름·브랜드·가격으로 바꾼다 (RecommendApi가 호출).
     * 찜·장바구니 상태는 그대로 둔다. 하나라도 바뀌었으면 true
     */
    public boolean updateServerDetails(String brand, String name, int price) {
        boolean changed = !this.brand.equals(brand) || !this.name.equals(name) || this.price != price;
        this.brand = brand;
        this.name = name;
        this.price = price;
        return changed;
    }

    // 상품 필터 정보 설정
    public void setFilterInfo(
            String category,
            String[] colors,
            String[] styles,
            String[] seasons
    ) {
        this.category = category == null ? "" : category;

        this.colors.clear();
        this.styles.clear();
        this.seasons.clear();

        if (colors != null) {
            this.colors.addAll(Arrays.asList(colors));
        }

        if (styles != null) {
            this.styles.addAll(Arrays.asList(styles));
        }

        if (seasons != null) {
            this.seasons.addAll(Arrays.asList(seasons));
        }
    }
}
