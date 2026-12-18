package com.universalrp.tamilkeyboard;

import java.util.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Local, deterministic offers. Only explicit replacements can fire on Space. */
final class SmartWords {
    static final Map<String,String> FIX=map("recive=receive;applicaton=application;tommorow=tomorrow;tomorow=tomorrow;definately=definitely;goverment=government;messge=message;freind=friend;becouse=because;somthing=something;teh=the;thier=their;adn=and;wierd=weird;seperate=separate;sucess=success;langauge=language;keybord=keyboard;pleese=please;whtasapp=WhatsApp;வனக்கம்=வணக்கம்;தமில்=தமிழ்;வால்த்துக்கள்=வாழ்த்துக்கள்;அலாகு=அழகு;சென்னையில்்=சென்னையில்;நன்றிி=நன்றி");
    static final Map<String,String> ROMAN=map("vanakkam=வணக்கம்;vanakam=வணக்கம்;eppadi=எப்படி;epdi=எப்படி;irukeenga=இருக்கீங்க;irukkeenga=இருக்கீங்க;irukka=இருக்க;iruken=இருக்கேன்;enna=என்ன;panreenga=பண்றீங்க;saptiya=சாப்பிட்டியா;nandri=நன்றி;naalaikku=நாளைக்கு;naalaiku=நாளைக்கு;tamil=தமிழ்;tamilan=தமிழன்;thamizh=தமிழ்;trichy=திருச்சி;chennai=சென்னை;vaazhthukkal=வாழ்த்துக்கள்;arivippu=அறிவிப்பு;ennoda=என்னோட;ungala=உங்களை;naan=நான்;nan=நான்;neenga=நீங்க;palli=பள்ளி;pallikku=பள்ளிக்கு;poren=போறேன்;varen=வரேன்;amma=அம்மா;appa=அப்பா;akka=அக்கா;anna=அண்ணா;veedu=வீடு;kaalai=காலை;maalai=மாலை;inru=இன்று;indru=இன்று;inge=இங்கே;enga=எங்க;enakku=எனக்கு;ungal=உங்கள்;romba=ரொம்ப;seri=சரி;illa=இல்லை;aama=ஆமா;thambi=தம்பி;madurai=மதுரை;kovai=கோவை;thanjavur=தஞ்சாவூர்;thiruchirappalli=திருச்சிராப்பள்ளி");
    static final Map<String,String> PHRASES=map("how are=you|things|we;thank you=very much|for|so much;good=morning|evening|night;i am=going|fine|ready;see you=tomorrow|soon|later;please=send|call|check;can you=please|send|help;what is=your|the|this;happy=birthday|anniversary;நீங்கள் எப்படி=இருக்கிறீர்கள்|இருக்கீங்க|உள்ளீர்கள்;நாளைக்கு காலை=வருகிறேன்|பார்க்கலாம்|சந்திப்போம்;மிக்க=நன்றி|மகிழ்ச்சி|அன்புடன்;காலை=வணக்கம்|உணவு;நீங்க=எப்படி|எங்க;எப்படி=இருக்கீங்க|இருக்கிறீர்கள்;நான்=நாளைக்கு|இன்று|வீட்டில்;வணக்கம்=நண்பா|நீங்கள்;நன்றி=வணக்கம்|நண்பா");
    static final Map<String,String> STYLE=map("he go=he goes;she go=she goes;i is=I am;he go to school everyday=He goes to school every day;நீங்க எங்க இருக்கீங்க=நீங்கள் எங்கே இருக்கிறீர்கள்;நான் நாளைக்கு வருகிறான்=நான் நாளைக்கு வருகிறேன்;தலை வழி=தலைவலி;இந்த பூவின் மனம்=இந்தப் பூவின் மணம்;இந்த பூவின் மனம் நன்றாக இருக்கிறது=இந்தப் பூவின் மணம் நன்றாக இருக்கிறது;பள்ளிக்கு போறேன்=பள்ளிக்குப் போறேன்;நான் வருகிறான்=நான் வருகிறேன்;நான்வருகிறேன்=நான் வருகிறேன்");
    static final Map<String,String> EMOJI=map("happy=😊 😄;birthday=🎂 🎁;love=❤️ 🥰;congratulations=🎉 👏;rain=🌧️ ☔;நன்றி=🙏;வணக்கம்=🙏;பிறந்தநாள்=🎂 🎉;சிரிப்பு=😂;மழை=🌧️;கோபம்=😡;பொங்கல்=🌾 ☀️;தீபாவளி=🪔");
    static final Map<String,String> SHORT=map(";gm=Good morning!;gn=Good night!;ty=Thank you very much.;van=வணக்கம்;nan=மிக்க நன்றி;rp=Rameshprathap R – RP Ideas");
    static Map<String,String> map(String lines){
        Map<String,String> m=new LinkedHashMap<>();
        for(String line:lines.split(";")) {int i=line.indexOf('=');if(i>0)m.put(line.substring(0,i),line.substring(i+1));}return m;
    }
    static String shortcut(String token){
        if(token.equals(";date"))return LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy"));
        if(token.equals(";time"))return LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"));
        return token.startsWith(";")?SHORT.get(token.substring(1)):null;
    }
    static final String[] V={"aa","ee","ii","oo","uu","ai","au","ei","ou","a","i","u","e","o"};
    static final String[] IN={"ஆ","ஈ","ஈ","ஊ","ஊ","ஐ","ஔ","ஏ","ஔ","அ","இ","உ","எ","ஒ"};
    static final String[] SIGN={"ா","ீ","ீ","ூ","ூ","ை","ௌ","ே","ௌ","","ி","ு","ெ","ொ"};
    static final Map<String,String> BASE=map("ng=ங;nj=ஞ;zh=ழ;th=த;dh=த;sh=ஷ;ch=ச;kh=க;ph=ப;rr=ற;ll=ள;nn=ண;k=க;g=க;c=ச;j=ஜ;t=ட;d=ட;n=ன;p=ப;b=ப;m=ம;y=ய;r=ர;l=ல;v=வ;w=வ;s=ச;h=ஹ;f=ஃப");
    static String roman(String key){
        if(ROMAN.containsKey(key))return ROMAN.get(key);
        if(!key.matches("[a-z]{1,32}"))return null;
        StringBuilder out=new StringBuilder();
        for(int i=0;i<key.length();){
            String base=null;
            for(String k:BASE.keySet())if(key.startsWith(k,i)){
                base=i==0&&k.equals("n")?"ந":BASE.get(k);i+=k.length();out.append(base);break;
            }
            int j=0;while(j<V.length&&!key.startsWith(V[j],i))j++;
            if(j<V.length){out.append(base==null?IN[j]:SIGN[j]);i+=V[j].length();}
            else if(base!=null)out.append("்");else return null;
        }return out.toString();
    }
    static String indian(String raw){
        StringBuilder b=new StringBuilder(raw);
        for(int i=raw.length()-3;i>0;i-=2)b.insert(i,',');return b.toString();
    }
    private static final String[] SMALL="zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
    private static final String[] TA="பூஜ்ஜியம் ஒன்று இரண்டு மூன்று நான்கு ஐந்து ஆறு ஏழு எட்டு ஒன்பது பத்து பதினொன்று பன்னிரண்டு பதின்மூன்று பதினான்கு பதினைந்து பதினாறு பதினேழு பதினெட்டு பத்தொன்பது".split(" ");
    static String number(int n,boolean ta){
        if(n<20)return (ta?TA:SMALL)[n];
        if(n<100){String[] tens=(ta?(n%10==0?"_ _ இருபது முப்பது நாற்பது ஐம்பது அறுபது எழுபது எண்பது தொண்ணூறு":"_ _ இருபத்து முப்பத்து நாற்பத்து ஐம்பத்து அறுபத்து எழுபத்து எண்பத்து தொண்ணூற்று"):"_ _ twenty thirty forty fifty sixty seventy eighty ninety").split(" ");return tens[n/10]+(n%10==0?"":" "+number(n%10,ta));}
        int scale=n>=10000000?10000000:n>=100000?100000:n>=1000?1000:100;
        int q=n/scale,r=n%scale;
        String part=number(q,ta)+" "+(ta?(scale==10000000?"கோடி":scale==100000?(r==0?"லட்சம்":"லட்சத்து"):(r==0?"ஆயிரம்":"ஆயிரத்து")):(scale==10000000?"crore":scale==100000?"lakh":scale==1000?"thousand":"hundred"));
        if(ta&&scale==100)part=(r==0?"_ நூறு இருநூறு முந்நூறு நானூறு ஐந்நூறு அறுநூறு எழுநூறு எண்ணூறு தொள்ளாயிரம்":"_ நூற்று இருநூற்று முந்நூற்று நானூற்று ஐந்நூற்று அறுநூற்று எழுநூற்று எண்ணூற்று தொள்ளாயிரத்து").split(" ")[q];
        if(ta&&scale==1000&&q==1)part=r==0?"ஆயிரம்":"ஆயிரத்து";
        return part+(r==0?"":" "+number(r,ta));
    }
    static String next(String before){
        String text=SuggestionEngine.normalized(before.trim());int i=text.lastIndexOf(' ');
        String pair=i<0?text:text.substring(text.lastIndexOf(' ',i-1)+1);
        return PHRASES.containsKey(pair)?PHRASES.get(pair):PHRASES.get(text.substring(i+1));
    }
    static String correct(String word,boolean advanced){
        String key=SuggestionEngine.normalized(word);
        if(!advanced && !(key.equals("teh")||key.equals("recive")||key.equals("tommorow")||key.equals("definately")||key.equals("adn")||key.equals("நன்றிி")))return null;
        String fix=FIX.get(key);return fix==null?null:SuggestionEngine.caseMatch(fix,word);
    }
}
