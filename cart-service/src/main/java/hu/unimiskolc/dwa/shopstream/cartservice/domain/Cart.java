package hu.unimiskolc.dwa.shopstream.cartservice.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.TimeToLive;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@RedisHash("carts")
public class Cart implements Serializable {

    /** 24 hours: a cart that is not touched for a day disappears. */
    public static final long DEFAULT_TTL_SECONDS = 24 * 60 * 60;

    @Id
    private String userId;

    private List<CartItem> items = new ArrayList<>();

    @TimeToLive
    private Long timeToLive = DEFAULT_TTL_SECONDS;

    protected Cart() {
        // for Spring Data Redis
    }

    public Cart(String userId) {
        this.userId = userId;
    }

    public void addItem(Long productId, int quantity) {
        CartItem existing = findItem(productId);
        if (existing == null) {
            items.add(new CartItem(productId, quantity));
        } else {
            existing.setQuantity(existing.getQuantity() + quantity);
        }
        touch();
    }

    public void setQuantity(Long productId, int quantity) {
        CartItem existing = findItem(productId);
        if (quantity <= 0) {
            items.removeIf(item -> item.getProductId().equals(productId));
        } else if (existing == null) {
            items.add(new CartItem(productId, quantity));
        } else {
            existing.setQuantity(quantity);
        }
        touch();
    }

    public void removeItem(Long productId) {
        items.removeIf(item -> item.getProductId().equals(productId));
        touch();
    }

    public void clear() {
        items.clear();
        touch();
    }

    public int totalQuantity() {
        return items.stream().mapToInt(CartItem::getQuantity).sum();
    }

    private CartItem findItem(Long productId) {
        return items.stream().filter(item -> item.getProductId().equals(productId)).findFirst().orElse(null);
    }

    private void touch() {
        this.timeToLive = DEFAULT_TTL_SECONDS;
    }

    public String getUserId() {
        return userId;
    }

    public List<CartItem> getItems() {
        return items;
    }

    public Long getTimeToLive() {
        return timeToLive;
    }

    public void setTimeToLive(Long timeToLive) {
        this.timeToLive = timeToLive;
    }
}
