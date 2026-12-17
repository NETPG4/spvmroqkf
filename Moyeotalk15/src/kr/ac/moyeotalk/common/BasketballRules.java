package kr.ac.moyeotalk.common;

/** 화면과 서버가 함께 사용하는 연속 골인 규칙. 경기마다 0콤보에서 시작한다. */
public final class BasketballRules {
    private BasketballRules() {}
    private static final int[] WIDTHS = {16, 12, 8, 6, 4};
    private static int level(int combo) { return Math.max(0, Math.min(4, combo)); }
    // 양 끝을 포함한 성공 구간의 중심을 72.5로 유지하면서 콤보에 따라 폭을 줄인다.
    public static int min(int combo) { return (146 - WIDTHS[level(combo)]) / 2; }
    public static int max(int combo) { return min(combo) + WIDTHS[level(combo)] - 1; }
    public static int cycleMs(int combo) { return 4000 - 600 * level(combo); }
    public static int points(int combo) { return 2 * (level(combo) + 1); }
    public static boolean hit(int gauge, int combo) { return gauge >= min(combo) && gauge <= max(combo); }
    public static int gauge(long elapsedMs, int combo) {
        int cycle = cycleMs(combo);
        // 한 주기를 200칸으로 나누고 후반 100칸을 역순으로 계산해 게이지를 왕복시킨다.
        int position = (int) ((Math.max(0, elapsedMs) % cycle) * 200 / cycle);
        return position > 100 ? 200 - position : position;
    }
}
