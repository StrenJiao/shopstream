package hu.unimiskolc.dwa.shopstream.cartservice.domain;

import java.io.Serializable;

public class CartItem implements Serializable {

    private Long productId;
    private int quantity;

    protected CartItem() {
        // for serialization
    }

    public CartItem(Long productId, int quantity) {
        this.productId = productId;
        this.quantity = quantity;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }
}
