package kr.ac.moyeotalk.server.user;

/** 접속자를 구분할 때는 userId를 쓰고 화면에는 nickname을 표시한다. */
public record User(String userId, String nickname) {}
