// @name HitFX
// @version 1.1
// @author Semsic
// @description Mostra o dano que o player causou em formato flutuante

// Nota: NÃO declare "public class ... extends ScriptDefaults" aqui.
// O sistema wraps este código automaticamente dentro de uma classe que já
// estende ScriptDefaults, importando keystrokesmod.script.model.* e java.util.*.

// Cada indicador: [worldX, worldY, worldZ, dano, timestampMs(double)]
private final List<double[]> indicators = new ArrayList<>();

// Snapshot de HP do alvo no momento do hit: entityId → (hp + absorção)
private final Map<Integer, Float> attackSnapshot = new HashMap<>();

// IDs de entidades que atacamos aguardando confirmação de dano pelo servidor
private final Set<Integer> pendingEntities = new HashSet<>();

private static final int   DISPLAY_MS = 1800; // duração do indicador em ms
private static final float FLOAT_SPD  = 0.8f; // velocidade de subida (blocos/s)

// ──────────────────────────────────────────────────────────────────────────
// Evento: dispara quando o jogador ataca uma entidade
// ──────────────────────────────────────────────────────────────────────────
public boolean onAttackEntity(Entity target, Entity attacker) {
    if (attacker.isUser && target.isLiving && !target.isUser) {
        float hp = target.getHealth() + target.getAbsorption();
        attackSnapshot.put(target.entityId, hp);
        pendingEntities.add(target.entityId);
    }
    return true;
}

// ──────────────────────────────────────────────────────────────────────────
// Evento: a cada tick do jogo — verifica se a entidade atacada perdeu vida
// ──────────────────────────────────────────────────────────────────────────
public void onPostUpdate() {
    if (!pendingEntities.isEmpty()) {
        Iterator<Integer> it = pendingEntities.iterator();
        while (it.hasNext()) {
            int id = it.next();
            Entity entity = world.getEntityById(id);

            if (entity == null || !entity.isLiving) {
                it.remove();
                attackSnapshot.remove(id);
                continue;
            }

            Float prevHp = attackSnapshot.get(id);
            if (prevHp == null) {
                it.remove();
                continue;
            }

            float currentHp = entity.getHealth() + entity.getAbsorption();
            float damage = prevHp - currentHp;

            if (damage > 0f) {
                Vec3 pos = entity.getBlockPosition();
                indicators.add(new double[]{
                    pos.x + 0.5,
                    pos.y + 2.2,
                    pos.z + 0.5,
                    (double) damage,
                    (double) System.currentTimeMillis()
                });
                it.remove();
                attackSnapshot.remove(id);
            }
            // damage == 0: servidor ainda não confirmou o dano; aguarda próximo tick
        }
    }

    // Limpa indicadores expirados (safety)
    long now = System.currentTimeMillis();
    Iterator<double[]> cleanIt = indicators.iterator();
    while (cleanIt.hasNext()) {
        if (now - (long) cleanIt.next()[4] > DISPLAY_MS + 500) {
            cleanIt.remove();
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// Evento: a cada frame de render do mundo — desenha os textos flutuantes
// ──────────────────────────────────────────────────────────────────────────
public void onRenderWorld(float partialTicks) {
    if (indicators.isEmpty()) return;

    long now = System.currentTimeMillis();
    Iterator<double[]> it = indicators.iterator();
    while (it.hasNext()) {
        double[] ind = it.next();
        long elapsed = now - (long) ind[4];

        if (elapsed > DISPLAY_MS) {
            it.remove();
            continue;
        }

        float progress = (float) elapsed / (float) DISPLAY_MS; // 0.0 → 1.0
        float alpha    = 1.0f - progress;                       // fade out

        // Posição sobe suavemente com o tempo
        double renderY = ind[1] + (FLOAT_SPD * progress);

        // Formata o dano (ex: "-7" ou "-3.5")
        float dmg = (float) ind[3];
        String text;
        if (dmg == (int) dmg) {
            text = "-" + (int) dmg;
        } else {
            text = "-" + String.format("%.1f", dmg);
        }

        Vec3 pos   = new Vec3(ind[0], renderY, ind[2]);
        int  color = buildColor(255, 80, 80, alpha); // vermelho com fade

        render.text3d(text, pos, 1.4f, true, false, false, color);
    }
}

// ──────────────────────────────────────────────────────────────────────────
// Utilitário: monta int ARGB com alpha variável
// ──────────────────────────────────────────────────────────────────────────
private int buildColor(int r, int g, int b, float alpha) {
    int a = (int)(alpha * 255);
    if (a < 0) a = 0;
    if (a > 255) a = 255;
    return (a << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
}
