package org.saath.detector;
import java.nio.file.*;
import java.util.*;

public final class TrigramParity {
    public static void main(String[] args) throws Exception {
        Path base = Path.of(args[0]);
        List<String> lines = Files.readAllLines(base.resolve("intent.tsv"));
        Map<String,Integer> baseline = new HashMap<>();
        for (int i=1; i<lines.size(); i++) baseline.put(lines.get(i), i+1);
        try (IntentModel model = new IntentModel(null, base + "/")) {
            var f = IntentModel.class.getDeclaredField("gramsByFeature");
            f.setAccessible(true);
            Object grams = f.get(model);
            var type = grams.getClass();
            var packed = type.getDeclaredMethod("pack", int.class, int.class, int.class);
            var get = type.getDeclaredMethod("get", long.class);
            var put = type.getDeclaredMethod("put", long.class, int.class);
            var ids = type.getDeclaredField("ids");
            for (var m : List.of(packed,get,put,ids)) m.setAccessible(true);
            var wf = IntentModel.class.getDeclaredField("wordsByFeature");
            wf.setAccessible(true);
            Map<?, ?> words = (Map<?, ?>) wf.get(model);
            int count = 0;
            for (var entry : baseline.entrySet()){
                String key = entry.getKey();
                if (key.startsWith("=") && !entry.getValue().equals(words.get(key)))
                    throw new AssertionError("Word id differs");
                int[] cps = key.codePoints().toArray();
                if (cps.length!=3) continue;
                long raw = (long) packed.invoke(null,cps[0],cps[1],cps[2]);
                if (!entry.getValue().equals(get.invoke(grams,raw)))
                    throw new AssertionError("Canonical trigram id differs");
                count++;
            }
            // Test zero packed key stays usable, and all 21-bit fields remain distinct.
            Set<Long> extremes = new HashSet<>();
            int[] boundaries = {0, 127, 0xd7ff, 0xe000, 0xffff, 0x10000, 0x10ffff};
            for (int a:boundaries) for (int b:boundaries) for (int c:boundaries)
                extremes.add((long)packed.invoke(null,a,b,c));
            if (extremes.size()!=343) throw new AssertionError("Packed field collision");
            var constructor=type.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object table=constructor.newInstance();
            int id=2;
            Map<Long,Integer> expected=new HashMap<>();
            for(long key:extremes) {
                put.invoke(table,key,id);
                expected.put(key,id++);
            }
            for(var e:expected.entrySet())
                if(!e.getValue().equals(get.invoke(table,e.getKey())))throw new AssertionError("Key lost");
            put.invoke(table,0L,9999);
            if(!Integer.valueOf(9999).equals(get.invoke(table,0L))) throw new AssertionError("Overwrite failed");
            System.out.printf("Verified %d exact trigram IDs, %d exact word IDs, %d boundary keys across growth; model table %d slots%n",
                count, words.size(), extremes.size(), ((int[]) ids.get(grams)).length);
        }
    }
}
