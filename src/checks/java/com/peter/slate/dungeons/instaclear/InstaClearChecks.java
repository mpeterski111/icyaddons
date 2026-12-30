package com.peter.slate.dungeons.instaclear;
import static com.peter.slate.dungeons.instaclear.BloodRushMap.State.*;

public final class InstaClearChecks {
    public static void main(String[] args) {
        check(!BloodRushMap.qualifies(true,true,false,DISCOVERED,CLEARED),"ordinary discovered-to-cleared is not IC");
        for(var old:new BloodRushMap.State[]{UNOPENED,UNDISCOVERED})for(var next:new BloodRushMap.State[]{CLEARED,GREEN}) {
            check(BloodRushMap.qualifies(true,true,false,old,next),"dtMap direct transition");
            check(!BloodRushMap.qualifies(false,true,false,old,next),"requires dungeon start");
            check(!BloodRushMap.qualifies(true,false,false,old,next),"requires rush room");
            check(!BloodRushMap.qualifies(true,true,true,old,next),"excludes Fairy");
        }
        for(int initial:new int[]{0,85,119}) {
            var detector=new BloodRushMap();byte[] map=map(initial,119,63);
            check(detector.update(map,7,true)==0,"initial hidden room");map[13+13*128]=34;
            check(detector.update(map,7,true)==1,"hidden rush room jumps directly to cleared");
            check(detector.update(map,7,true)==0,"duplicate packet deduplication");
        }
        var detector=new BloodRushMap();byte[] normal=map(63,119,63);detector.update(normal,7,true);normal[13+13*128]=34;
        check(detector.update(normal,7,true)==0,"normal clear ignored even without key drops");
        detector.reset();byte[] other=map(85,63,63);detector.update(other,7,true);other[13+13*128]=34;
        check(detector.update(other,7,true)==0,"non-rush clear ignored");
        detector.reset();byte[] fairy=map(85,119,82);detector.update(fairy,7,true);fairy[13+13*128]=30;
        check(detector.update(fairy,7,true)==0,"Fairy color excluded");
        detector.reset();byte[] before=map(85,119,63);detector.update(before,7,false);before[13+13*128]=34;
        check(detector.update(before,7,false)==0&&detector.update(before,7,true)==0,"no retroactive pre-start alert");
        detector.reset();byte[] large=map(85,0,63);square(large,25,5,16,63);large[33+13*128]=85;large[22+6*128]=63;large[41+13*128]=119;
        detector.update(large,7,true);large[13+13*128]=34;large[33+13*128]=34;
        check(detector.update(large,7,true)==1,"multi-tile rush room announces once");
        check(InstaClearAlert.startMessage("§r"+InstaClearAlert.START)&&!InstaClearAlert.startMessage("Party > Bob: "+InstaClearAlert.START),"only server start cue");
        check(InstaClearAlert.MESSAGE.equals("[icyaddons] room insta cleared"),"requested party message");
        System.out.println("dtMap direct transitions, rush doors, Fairy exclusion, dungeon start, deduplication and multi-tile checks passed.");
    }
    private static byte[] map(int center,int door,int type){byte[] map=new byte[16384];square(map,45,45,16,30);square(map,5,5,16,type);map[13+13*128]=(byte)center;map[21+13*128]=(byte)door;return map;}
    private static void square(byte[] map,int x,int z,int size,int color){for(int dz=0;dz<size;dz++)for(int dx=0;dx<size;dx++)map[x+dx+(z+dz)*128]=(byte)color;}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
