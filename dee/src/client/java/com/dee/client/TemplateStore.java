package com.dee.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * 템플릿(내보낸 디스플레이 묶음) 저장소. 클라이언트 전용이다.
 * config/dee_templates/이름.mcfunction 에 저장한다. 그냥 summon 명령 모음이라서 데이터팩 함수로도 쓸 수 있고,
 * 파일을 그대로 다른 사람에게 줘도 된다. 에디터가 쓰는 정보는 # 주석(마인크래프트가 무시한다)에 넣는다.
 *
 *   # dee-template 1
 *   # dee:center x y z            붙여넣을 때 이 점이 십자선 위치에 온다
 *   # dee:group TAB 0,1,2         그룹. 번호는 파일의 summon 줄 순서(0부터)
 *   summon text_display x y z {...}
 */
final class TemplateStore {
    private TemplateStore() {}

    private static final String EXT = ".mcfunction";
    private static final String CENTER = "# dee:center ";
    private static final String GROUP = "# dee:group ";

    record Info(String name, int count, long modified) {}

    record Loaded(List<EntitySnapshot> snaps, List<List<Integer>> groups, Vec3 center) {}

    static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("dee_templates");
    }

    /** 파일 이름으로 쓸 수 없는 글자를 _ 로 바꾼다. 비면 null. */
    static String sanitize(String raw) {
        String s = raw.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        while (s.startsWith(".")) s = s.substring(1);
        if (s.length() > 60) s = s.substring(0, 60);
        return s.isBlank() ? null : s.trim();
    }

    private static Path pathOf(String name) {
        return dir().resolve(name + EXT);
    }

    static boolean exists(String name) {
        return Files.exists(pathOf(name));
    }

    /** 저장된 템플릿 목록. 최근에 만든 것이 앞. */
    static List<Info> list() {
        List<Info> out = new ArrayList<>();
        Path d = dir();
        if (!Files.isDirectory(d)) return out;
        try (Stream<Path> files = Files.list(d)) {
            for (Path f : (Iterable<Path>) files::iterator) {
                String file = f.getFileName().toString();
                if (!file.toLowerCase(Locale.ROOT).endsWith(EXT)) continue;
                String name = file.substring(0, file.length() - EXT.length());
                int count = 0;
                long modified = 0;
                try {
                    for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                        if (line.startsWith("summon ")) count++;
                    }
                    modified = Files.getLastModifiedTime(f).toMillis();
                } catch (IOException ignored) {
                    // 못 읽는 파일도 목록에는 0개로 보여 준다
                }
                out.add(new Info(name, count, modified));
            }
        } catch (IOException ignored) {
            // 목록을 못 읽으면 빈 목록
        }
        out.sort(Comparator.comparingLong(Info::modified).reversed());
        return out;
    }

    /** 저장한다. 같은 이름이 있으면 덮어쓴다. 실패하면 false. */
    static boolean save(String name, List<EntitySnapshot> snaps, List<List<Integer>> groups, Vec3 center) {
        List<String> lines = new ArrayList<>();
        lines.add("# dee-template 1");
        lines.add(String.format(Locale.ROOT, "%s%.5f %.5f %.5f", CENTER, center.x, center.y, center.z));
        for (List<Integer> g : groups) {
            StringBuilder sb = new StringBuilder(GROUP).append('\t');
            for (int i = 0; i < g.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(g.get(i));
            }
            lines.add(sb.toString());
        }
        for (EntitySnapshot s : snaps) lines.add(s.exportCommand());
        return FileIo.writeLines(pathOf(name), lines);
    }

    /** 불러온다. 파일이 없거나 쓸 수 있는 summon 줄이 하나도 없으면 empty. 읽을 수 없는 줄은 건너뛴다. */
    static Optional<Loaded> load(String name) {
        Path f = pathOf(name);
        if (!Files.exists(f)) return Optional.empty();
        List<String> lines;
        try {
            lines = Files.readAllLines(f, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return Optional.empty();
        }

        List<EntitySnapshot> snaps = new ArrayList<>();
        List<List<Integer>> groups = new ArrayList<>();
        Vec3 center = null;
        // 그룹 번호는 파일의 summon 줄 순서 기준이다. 못 읽은 줄이 있으면 번호가 어긋나지 않게 대응표를 만든다.
        List<Integer> lineToSnap = new ArrayList<>();
        List<String> groupLines = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith(CENTER)) {
                String[] p = line.substring(CENTER.length()).trim().split("\\s+");
                if (p.length == 3) {
                    try {
                        center = new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
                    } catch (NumberFormatException ignored) {
                        // 중심은 아래에서 평균으로 대신한다
                    }
                }
            } else if (line.startsWith(GROUP)) {
                groupLines.add(line.substring(GROUP.length()));
            } else if (line.startsWith("summon ")) {
                Optional<EntitySnapshot> s = EntitySnapshot.fromSummon(line);
                if (s.isPresent()) {
                    lineToSnap.add(snaps.size());
                    snaps.add(s.get());
                } else {
                    lineToSnap.add(-1);
                }
            }
        }
        if (snaps.isEmpty()) return Optional.empty();

        for (String g : groupLines) {
            String body = g.trim();
            List<Integer> idx = new ArrayList<>();
            for (String part : body.split(",")) {
                try {
                    int n = Integer.parseInt(part.trim());
                    if (n >= 0 && n < lineToSnap.size() && lineToSnap.get(n) >= 0) idx.add(lineToSnap.get(n));
                } catch (NumberFormatException ignored) {
                    // 깨진 번호는 건너뛴다
                }
            }
            if (idx.size() >= 2) groups.add(idx);
        }

        if (center == null) {
            Vec3 sum = Vec3.ZERO;
            for (EntitySnapshot s : snaps) sum = sum.add(s.pos);
            center = sum.scale(1.0 / snaps.size());
        }
        return Optional.of(new Loaded(snaps, groups, center));
    }

    static boolean delete(String name) {
        try {
            return Files.deleteIfExists(pathOf(name));
        } catch (IOException e) {
            return false;
        }
    }
}