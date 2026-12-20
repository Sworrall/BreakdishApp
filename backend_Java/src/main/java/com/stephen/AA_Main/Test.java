package com.stephen.AA_Main;

public class Test {
    public static void main(String[] args) {
        buildBrackets();
    }


    public static void buildBrackets(){
        int parties = 14;

        System.out.println(parties);

        while (!isPowerOf2(parties)){
            parties++;
            System.out.println("Bye Added");
        }

        while (parties > 1){
            for (int i = 0; i<parties; i+=2) {
                System.out.println("Party " + i);
                System.out.println("Party " + (i+1));
            }
            System.out.println();
            parties = parties/2;
        }
    }

    private static boolean isPowerOf2(int n) {
        return n > 0 && (n & (n - 1)) == 0;
    }
}
