package com.capstone.fit.domain;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

/**
 * 상품 (Model). 시작할 때 시연 상품 파일(products.json)에서 DB로 한 번 넣는다 (DataSeeder).
 * tags는 B 파트 태그 이름(fit:slim, sil:IH …)이고 점수 계산에 쓴다. 나머지는 화면 표시용이다.
 */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @Column(name = "product_id", length = 32)
    private String productId;

    @Column(nullable = false)
    private String productName;

    /** top | outer | pants | skirt | dress */
    @Column(nullable = false, length = 16)
    private String clothingType;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_tags", joinColumns = @JoinColumn(name = "product_id"))
    @OrderColumn(name = "position")
    @Column(name = "tag", length = 64)
    private List<String> tags = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_seasons", joinColumns = @JoinColumn(name = "product_id"))
    @OrderColumn(name = "position")
    @Column(name = "season", length = 16)
    private List<String> seasons = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_colors", joinColumns = @JoinColumn(name = "product_id"))
    @OrderColumn(name = "position")
    @Column(name = "color", length = 32)
    private List<String> colors = new ArrayList<>();

    /** 인기도 0~1 */
    private double popularity;

    private int price;

    private String brand;

    private boolean newArrival;

    @Column(length = 4000)
    private String description;

    /** 옷 치수표 {"sizes", "rows"} JSON 그대로 (표시용, 점수에는 안 씀) */
    @Column(length = 4000)
    private String sizeTableJson;

    private String imageFile;

    /** 사진 출처. "etri"면 화면에 출처를 적는다 */
    private String dataSource;

    protected Product() {
    }

    public Product(String productId, String productName, String clothingType, List<String> tags,
                   List<String> seasons, double popularity) {
        this.productId = productId;
        this.productName = productName;
        this.clothingType = clothingType;
        this.tags = new ArrayList<>(tags);
        this.seasons = new ArrayList<>(seasons);
        this.popularity = popularity;
    }

    public String getProductId() {
        return productId;
    }

    public String getProductName() {
        return productName;
    }

    public String getClothingType() {
        return clothingType;
    }

    public List<String> getTags() {
        return tags;
    }

    public List<String> getSeasons() {
        return seasons;
    }

    public List<String> getColors() {
        return colors;
    }

    public void setColors(List<String> colors) {
        this.colors = new ArrayList<>(colors);
    }

    public double getPopularity() {
        return popularity;
    }

    public int getPrice() {
        return price;
    }

    public void setPrice(int price) {
        this.price = price;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public boolean isNewArrival() {
        return newArrival;
    }

    public void setNewArrival(boolean newArrival) {
        this.newArrival = newArrival;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getSizeTableJson() {
        return sizeTableJson;
    }

    public void setSizeTableJson(String sizeTableJson) {
        this.sizeTableJson = sizeTableJson;
    }

    public String getImageFile() {
        return imageFile;
    }

    public void setImageFile(String imageFile) {
        this.imageFile = imageFile;
    }

    public String getDataSource() {
        return dataSource;
    }

    public void setDataSource(String dataSource) {
        this.dataSource = dataSource;
    }
}
