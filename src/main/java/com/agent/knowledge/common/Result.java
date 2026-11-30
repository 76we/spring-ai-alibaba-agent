package com.agent.knowledge.common;

public record Result<T>(String code,String message,T data) {
    public static <T> Result<T> ok(T data){
        return new Result<>("0","ok",data);
    }
    public static <T> Result<T> fail(String code,String message){
        return new Result<>(code,message,null);
    }
}
