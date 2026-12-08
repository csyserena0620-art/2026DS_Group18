package com.group18.band.presentation;

import com.group18.band.query.InvalidQueryException;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * 將例外轉成 JSON 錯誤回應：{"error": "...", "message": "..."}。負責人：A
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(InvalidQueryException.class)
    public ResponseEntity<Map<String, String>> invalidQuery(InvalidQueryException e) {
        return ResponseEntity.badRequest().body(Map.of("error", "INVALID_QUERY", "message", e.getMessage()));
    }

    /** 骨架階段尚未實作的功能回傳 501，前端可先用 mock 資料開發。 */
    @ExceptionHandler(UnsupportedOperationException.class)
    public ResponseEntity<Map<String, String>> notImplemented(UnsupportedOperationException e) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(Map.of("error", "NOT_IMPLEMENTED", "message", String.valueOf(e.getMessage())));
    }

    /**
     * 延遲建立的 Bean（WeightTable、DecisionTree）失敗時，Spring 會把原本的例外包成 BeanCreationException。
     * 若根本原因是「尚未實作」，同樣回 501；其他原因則回 500。
     */
    @ExceptionHandler(BeanCreationException.class)
    public ResponseEntity<Map<String, String>> beanCreation(BeanCreationException e) {
        if (NestedExceptionUtils.getMostSpecificCause(e) instanceof UnsupportedOperationException cause) {
            return notImplemented(cause);
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "INTERNAL_ERROR", "message", "伺服器元件初始化失敗"));
    }
}
