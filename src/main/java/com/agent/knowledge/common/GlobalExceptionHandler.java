package com.agent.knowledge.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BizException.class)
    public Result<Void> biz(BizException e){
        return Result.fail(e.getCode(),e.getMessage());
    }


    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> valid(MethodArgumentNotValidException e){
        String msg = e.getBindingResult().getFieldError()
                ==null?"参数错误":e.getBindingResult().getFieldError().getDefaultMessage();
        return Result.fail("400",msg);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> other(Exception e){
        log.error("未处理异常",e);
        return Result.fail("500","系统繁忙，请稍后再试");
    }
}
