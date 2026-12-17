package kr.ac.moyeotalk.common;

/** 경계 판정과 왕복 게이지가 모든 콤보 단계에서 일관되는지 검사한다. */
public final class BasketballRulesTest {
    public static void main(String[] args) {
        int[] mins={65,67,69,70,71}, maxs={80,78,76,75,74};
        for(int combo=0;combo<5;combo++) {
            check(BasketballRules.min(combo)==mins[combo] && BasketballRules.max(combo)==maxs[combo], "성공 구간");
            check(BasketballRules.points(combo)==2*(combo+1), "배점");
            int cycle=4000-600*combo;
            check(BasketballRules.cycleMs(combo)==cycle, "속도");
            check(BasketballRules.gauge(0,combo)==0 && BasketballRules.gauge(cycle/2,combo)==100
                    && BasketballRules.gauge(cycle,combo)==0, "왕복 주기");
            check(BasketballRules.hit(mins[combo],combo)&&BasketballRules.hit(maxs[combo],combo),"경계 포함");
            check(!BasketballRules.hit(mins[combo]-1,combo)&&!BasketballRules.hit(maxs[combo]+1,combo),"구간 밖 실패");
            for(int ms=0;ms<cycle*2;ms++) {
                int gauge=BasketballRules.gauge(ms,combo);
                check(gauge>=0&&gauge<=100,"게이지 범위");
            }
        }
        check(BasketballRules.points(100)==10 && BasketballRules.cycleMs(100)==1600,"난이도 상한");
        System.out.println("PASS: 콤보별 성공 구간·배점·게이지 왕복·경계·상한");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
