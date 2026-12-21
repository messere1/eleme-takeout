package cn.edu.tju.takeout.product;

import cn.edu.tju.takeout.catalog.Category;
import cn.edu.tju.takeout.catalog.CategoryMapper;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ProductService {
    private static final String DENIED = "无权操作该店铺";
    private final ProductMapper products;
    private final CategoryMapper categories;
    private final ProductAccess access;

    public ProductService(ProductMapper products, CategoryMapper categories, ProductAccess access) {
        this.products = products;
        this.categories = categories;
        this.access = access;
    }

    public ProductView create(Long merchantId, Long shopId, ProductRequest request) {
        access.requireShop(merchantId, shopId, DENIED);
        Category category = requireShopCategory(shopId, request.categoryId());
        Product product = Product.of(null, shopId, category.getId(), request.name(),
                request.description(), request.price(), request.stock(), "OFF_SALE");
        products.insert(product);
        return ProductView.from(product);
    }

    @org.springframework.transaction.annotation.Transactional
    public ProductView update(Long merchantId, Long productId, ProductRequest request) {
        Product product = access.requireProduct(merchantId, productId, DENIED);
        requireShopCategory(product.getShopId(), request.categoryId());
        if (products.requiresMallRepricing(productId, request.price()))
            throw new BusinessException(org.springframework.http.HttpStatus.CONFLICT,"MALL_PRICE_REQUIRED",
                    "请同步设置积分商城价格");
        product.update(request);
        products.update(product);
        return ProductView.from(product);
    }

    private Category requireShopCategory(Long shopId, Long categoryId) {
        Category category = categories.findById(categoryId)
                .orElseThrow(() -> BusinessException.notFound("分类不存在"));
        if (!category.getShopId().equals(shopId)) {
            throw BusinessException.conflict("分类不属于该店铺");
        }
        return category;
    }

    public ProductView changeStatus(Long merchantId, Long productId, ProductStatusRequest request) {
        Product product = access.requireProduct(merchantId, productId, DENIED);
        product.changeStatus(request.status());
        products.updateStatus(product);
        return ProductView.from(product);
    }

    public void delete(Long merchantId, Long productId) {
        access.requireProduct(merchantId, productId, DENIED);
        products.logicalDelete(productId);
    }

    public List<ProductView> listVisible(Long shopId, Long categoryId) {
        return products.findVisibleByShopAndCategory(shopId, categoryId).stream()
                .map(ProductView::from).toList();
    }

    public ProductPage listVisible(Long categoryId, Integer page, Integer size) {
        int currentPage = page == null ? 1 : page;
        int pageSize = size == null ? 20 : size;
        if (currentPage < 1) {
            throw BusinessException.validation("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > 100) {
            throw BusinessException.validation("每页数量必须在1到100之间");
        }
        PageRequest pagination = new PageRequest(currentPage, pageSize);
        categories.findById(categoryId).orElseThrow(() -> BusinessException.notFound("分类不存在"));
        List<ProductView> items = products.findVisiblePageByCategoryId(categoryId, pageSize, pagination.offset())
                .stream().map(ProductView::from).toList();
        long total = products.countVisibleByCategoryId(categoryId);
        return new ProductPage(items, currentPage, pageSize, total, pagination.totalPages(total));
    }

    public ProductView getVisibleProduct(Long productId) {
        return products.findVisibleById(productId).map(ProductView::from)
                .orElseThrow(() -> BusinessException.notFound("商品不存在"));
    }

    public List<ProductView> listForMerchant(Long merchantId) {
        return products.findAllByShopId(access.shopId(merchantId)).stream().map(ProductView::from).toList();
    }
}
