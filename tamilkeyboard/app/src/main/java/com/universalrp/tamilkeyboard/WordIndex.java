package com.universalrp.tamilkeyboard;

import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import android.content.Context;

/** Base lists retain frequency order. Sorted supplements are loaded off the IME thread. */
final class WordIndex {
    private static volatile List<String> extraEn=Collections.emptyList(), extraTa=Collections.emptyList();
    private static boolean started;
    static synchronized void start(Context context){
        if(started)return; started=true;
        Context c=context.getApplicationContext();
        new Thread(()->{extraTa=read(c,"ta");extraEn=read(c,"en");},"Tamilan dictionary").start();
    }
    private static List<String> read(Context c,String lang){
        ArrayList<String> words=new ArrayList<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getAssets().open(lang+"-extra.txt"),StandardCharsets.UTF_8))){
            String line;while((line=r.readLine())!=null)words.add(line);
        }catch(IOException ignored){return Collections.emptyList();}return words;
    }
    static boolean known(String key,boolean ta){return Collections.binarySearch(ta?extraTa:extraEn,key)>=0;}
    static void offer(Set<String> offers,String key,boolean ta,SuggestionEngine engine){
        if(key.length()<3||key.length()>32)return;
        List<String> words=ta?extraTa:extraEn;
        if(ta)for(String group:new String[]{"லளழ","நணன","ரற","ிீ","ுூ","ெே","ொோ"}){
            for(int i=0;i<key.length();i++)if(group.indexOf(key.charAt(i))>=0)for(char c:group.toCharArray()){
                if(c==key.charAt(i))continue;
                String alt=key.substring(0,i)+c+key.substring(i+1);
                if(known(alt,true)||engine.isCompleteWord(alt,true))offers.add(alt);
            }
        }
        int idx=Collections.binarySearch(words,key);
        if(idx<0)idx=-idx-1;else idx++;
        for(int i=idx;i<Math.min(words.size(),idx+3)&&words.get(i).startsWith(key);i++)offers.add(words.get(i));
    }
}
