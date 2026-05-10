package com.example.ordersystem.order.service;

import com.example.ordersystem.order.dto.OrderDetailDTO;
import com.example.ordersystem.order.entity.Order;
import com.example.ordersystem.order.entity.OrderItem;
import com.example.ordersystem.order.repository.OrderItemRepository;
import com.example.ordersystem.order.repository.OrderRepository;
import com.example.ordersystem.product.entity.Product;
import com.example.ordersystem.product.repository.ProductRepository;
import com.example.ordersystem.user.entity.User;
import com.example.ordersystem.user.repository.UserRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Profile("optimized")
public class OrderServiceOptimized implements OrderService {
    
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    
    public OrderServiceOptimized(OrderRepository orderRepository,
                                OrderItemRepository orderItemRepository,
                                UserRepository userRepository,
                                ProductRepository productRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }
    
    @Override
    @Cacheable(value = "orders", key = "'all:page:' + #pageable.pageNumber + ':size:' + #pageable.pageSize", cacheManager = "redisCacheManager")
    public Page<OrderDetailDTO> getAllOrders(Pageable pageable) {
        Page<Order> orders = orderRepository.findAllWithItems(pageable);
        return orders.map(this::convertToDTO);
    }
    
    @Override
    @Cacheable(value = "orders", key = "'user:' + #userId + ':page:' + #pageable.pageNumber + ':size:' + #pageable.pageSize", cacheManager = "redisCacheManager")
    public Page<OrderDetailDTO> getOrdersByUserId(Long userId, Pageable pageable) {
        Page<Order> orders = orderRepository.findByUserIdWithItems(userId, pageable);
        return orders.map(this::convertToDTO);
    }
    
    @Override
    @Cacheable(value = "orders", key = "'orderNo:' + #orderNo", cacheManager = "caffeineCacheManager")
    public Optional<OrderDetailDTO> getOrderByOrderNo(String orderNo) {
        return orderRepository.findByOrderNoWithItems(orderNo).map(this::convertToDTO);
    }
    
    @Override
    @Cacheable(value = "orders", key = "'id:' + #id", cacheManager = "caffeineCacheManager")
    public Optional<OrderDetailDTO> getOrderById(Long id) {
        return orderRepository.findByIdWithItems(id).map(this::convertToDTO);
    }
    
    private OrderDetailDTO convertToDTO(Order order) {
        OrderDetailDTO dto = new OrderDetailDTO();
        dto.setId(order.getId());
        dto.setOrderNo(order.getOrderNo());
        dto.setUserId(order.getUserId());
        dto.setTotalAmount(order.getTotalAmount());
        dto.setStatus(order.getStatus());
        dto.setShippingAddress(order.getShippingAddress());
        dto.setRemark(order.getRemark());
        dto.setCreatedAt(order.getCreatedAt());
        dto.setUpdatedAt(order.getUpdatedAt());
        
        User user = userRepository.findById(order.getUserId()).orElse(null);
        if (user != null) {
            dto.setUsername(user.getUsername());
        }
        
        List<OrderDetailDTO.OrderItemDTO> itemDTOs = new ArrayList<>();
        for (OrderItem item : order.getOrderItems()) {
            OrderDetailDTO.OrderItemDTO itemDTO = new OrderDetailDTO.OrderItemDTO();
            itemDTO.setId(item.getId());
            itemDTO.setProductId(item.getProductId());
            itemDTO.setQuantity(item.getQuantity());
            itemDTO.setUnitPrice(item.getUnitPrice());
            itemDTO.setSubtotal(item.getSubtotal());
            
            Product product = productRepository.findById(item.getProductId()).orElse(null);
            if (product != null) {
                itemDTO.setProductName(product.getName());
                itemDTO.setProductCategory(product.getCategory());
            }
            itemDTOs.add(itemDTO);
        }
        dto.setOrderItems(itemDTOs);
        
        return dto;
    }
    
    @Override
    @Transactional
    @CacheEvict(value = "orders", allEntries = true)
    public Order createOrder(Order order, List<OrderItem> orderItems) {
        Order savedOrder = orderRepository.save(order);
        for (OrderItem item : orderItems) {
            item.setOrder(savedOrder);
        }
        orderItemRepository.saveAll(orderItems);
        return savedOrder;
    }
    
    @Override
    @Transactional
    @CacheEvict(value = "orders", allEntries = true)
    public Order updateOrderStatus(Long id, String status) {
        return orderRepository.findById(id).map(order -> {
            order.setStatus(status);
            return orderRepository.save(order);
        }).orElseThrow(() -> new RuntimeException("Order not found with id: " + id));
    }
    
    @Override
    @Transactional
    @CacheEvict(value = "orders", allEntries = true)
    public void deleteOrder(Long id) {
        orderRepository.deleteById(id);
    }
}
