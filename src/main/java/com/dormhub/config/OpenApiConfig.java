package com.dormhub.config;

import com.dormhub.dto.request.SepayWebhookPayload;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

/** Documentation metadata only; authorization remains in SecurityConfig and services. */
@Configuration
@Profile("api-docs")
public class OpenApiConfig {
    private static final Set<String> PUBLIC_AUTH = Set.of(
            "login", "verifyEmail", "resendOtp", "forgotPassword", "resetPassword", "getCsrfToken", "logout");

    @Bean
    public OpenAPI dormHubOpenApi() {
        Components components = new Components()
                .addSecuritySchemes("cookieAuth", cookie("access_token",
                        "JWT HttpOnly do /auth/login cấp. Đăng nhập cùng origin; browser tự gửi cookie, không dùng Bearer."))
                .addSecuritySchemes("refreshCookie", cookie("refresh_token",
                        "Refresh cookie HttpOnly, Path=/api/v1/auth; rotation khi refresh."))
                .addSecuritySchemes("csrfHeader", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER).name("X-XSRF-TOKEN")
                        .description("GET /api/v1/auth/csrf trước mutation; header phải khớp cookie XSRF-TOKEN."))
                .addSecuritySchemes("sepayApiKey", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER).name("Authorization")
                        .description("Apikey <khóa tích hợp test>; không phải Bearer JWT. Có cơ chế HMAC legacy theo verifier."));
        ModelConverters.getInstance().read(SepayWebhookPayload.class).forEach(components::addSchemas);
        return new OpenAPI().components(components).info(new Info().title("DormHub API")
                .version("1.0")
                .description("Backend là nguồn nghiệp vụ chính thức. ApiResponse có code/message/data; "
                        + "Page, List, PDF và webhook có cấu trúc khác nhau. "
                        + "Try it out chỉ dùng database demo riêng, không gửi email hoặc thanh toán thật. "
                        + "Role trong mô tả không thay thế kiểm tra quyền sở hữu ở Service."));
    }

    @Bean
    public OperationCustomizer dormHubOperationMetadata() {
        return (operation, handler) -> {
            String controller = handler.getBeanType().getSimpleName();
            String method = handler.getMethod().getName();
            RequestMapping root = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), RequestMapping.class);
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), RequestMapping.class);
            String path = firstPath(root) + firstPath(mapping);
            boolean mutation = mapping != null && mapping.method().length > 0
                    && !Set.of(RequestMethod.GET, RequestMethod.HEAD, RequestMethod.OPTIONS).contains(mapping.method()[0]);
            boolean auth = controller.equals("AuthController");
            boolean webhook = controller.equals("SepayWebhookController");
            boolean publicEndpoint = controller.equals("PublicRoomController") || (auth && PUBLIC_AUTH.contains(method));
            boolean manager = path.startsWith("/api/v1/manager/") || path.startsWith("/api/v1/contracts")
                    || path.startsWith("/api/v1/invoices") || path.startsWith("/api/v1/room-monthly-charges")
                    || path.contains("manager-history") || path.endsWith("send-to-students")
                    || (auth && method.equals("register"));
            String role = manager ? "MANAGER" : path.startsWith("/api/v1/student/") ? "STUDENT" : "Đã đăng nhập";
            operation.setTags(List.of(controller));
            operation.setSummary(controller + "." + method);
            String description = publicEndpoint ? "Public theo SecurityConfig; Service vẫn kiểm dữ liệu/OTP/token khi cần."
                    : "Quyền endpoint: " + role + ". Service kiểm quyền sở hữu và trạng thái nghiệp vụ.";
            List<SecurityRequirement> requirements = new ArrayList<>();
            if (webhook) {
                description = "Webhook: xác thực Apikey hoặc HMAC/timestamp trước đối soát; không gọi giao dịch thật.";
                requirements.add(new SecurityRequirement().addList("sepayApiKey"));
                if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null) {
                    var content = operation.getRequestBody().getContent().get("application/json");
                    if (content != null) content.setSchema(new Schema<>().$ref("#/components/schemas/SepayWebhookPayload"));
                }
            } else if (auth && method.equals("refresh")) {
                requirements.add(new SecurityRequirement().addList("refreshCookie"));
                description = "Endpoint permitAll nhưng cần refresh_token hợp lệ; token cũ bị thu hồi khi rotation.";
            } else if (!publicEndpoint) {
                SecurityRequirement cookie = new SecurityRequirement().addList("cookieAuth");
                if (mutation && !auth && !controller.equals("AiChatController")) cookie.addList("csrfHeader");
                requirements.add(cookie);
            }
            if (mutation) description += " Thao tác có thể thay đổi phiên/dữ liệu hoặc gọi tích hợp ngoài; không chạy trên DB chính để thử.";
            if (auth) description += " /auth/** hiện miễn CSRF theo source; metadata không thay đổi ngoại lệ này.";
            if (controller.equals("DormApplicationController") && method.equals("submit"))
                description += " Cần hồ sơ/CIC hợp lệ, contractAccepted=true, phòng đủ điều kiện và không có quy trình mở.";
            if (controller.equals("StudentPaymentController") && method.equals("initiate"))
                description += " 201 khi tạo Payment, 200 khi reuse; số tiền lấy Invoice, không nhận total từ client.";
            if (controller.contains("Invoice") || controller.equals("StudentPaymentController"))
                description += " UTILITY chung theo lịch sử cư trú thực giao kỳ; ROOM_FEE/DEPOSIT theo hợp đồng của chính sinh viên.";
            if (controller.equals("RoomTransferController"))
                description += " APPROVED chỉ giữ suất; complete bàn giao mới thành COMPLETED, cập nhật hai phòng.";
            if (controller.equals("CheckoutController"))
                description += " Duyệt chưa kết thúc cư trú; complete kiểm công nợ và xử lý cọc trước Checkout.";
            if (controller.equals("StudentContractController"))
                description += " Preview/confirm lịch không phải Check-in thực tế; Manager xác nhận CHECKED_IN. PDF là bản tạo động.";
            if (path.endsWith("/pdf") && operation.getResponses() != null
                    && operation.getResponses().get("200") != null) {
                operation.getResponses().get("200").setContent(new io.swagger.v3.oas.models.media.Content()
                        .addMediaType("application/pdf", new io.swagger.v3.oas.models.media.MediaType()
                                .schema(new io.swagger.v3.oas.models.media.BinarySchema())));
            }
            operation.setDescription(description);
            operation.setSecurity(requirements);
            return operation;
        };
    }

    private static SecurityScheme cookie(String name, String description) {
        return new SecurityScheme().type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE)
                .name(name).description(description);
    }

    private static String firstPath(RequestMapping mapping) {
        return mapping == null || mapping.value().length == 0 ? "" : mapping.value()[0];
    }
}
