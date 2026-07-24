// @name HitFX
// @version 1.0
// @author Semsic
// @description Mostra o dano sofrido pelo jogador após cada hit em formato flutuante

import keystrokesmod.script.ScriptDefaults;
import keystrokesmod.script.model.*;
import java.util.*;

public class HitFX extends ScriptDefaults {

    // Cada indicador: [worldX, worldY, worldZ, damage, spawnTimeMs]
    private final List<double[]> indicators = new ArrayList<>();

    // Snapshot de HP no momento do hit (id → hp+absorção)
    private final Map<Integer, Float> attackSnapshot = new HashMap<>();

    // IDs de entidades que foram atacadas e aguardamos confirmação de dano
    private final Set<Integer> pendingEntities = new HashSet<>();

    private static final int DISPLAY_MS  = 1800;   // duração do indicador (ms)
    private static final float FLOAT_SPD = 0.8f;   // blocos por segundo (subida)

    // -----------------------------------------------------------------------
    // Evento: dispara quando o jogador ataca uma entidade
    // -----------------------------------------------------------------------
    public boolean onAttackEntity(Entity target, Entity attacker) {
        if (attacker.isUser && target.isLiving && !target.isUser) {
            float hp = target.getHealth() + target.getAbsorption();
            attackSnapshot.put(target.entityId, hp);
            pendingEntities.add(target.entityId);
        }
        return true; // não cancela o ataque
    }

    // -----------------------------------------------------------------------
    // Evento: todo tick — verifica se as entidades atacadas perderam vida
    // -----------------------------------------------------------------------
    public void onPostUpdate() {
        if (pendingEntities.isEmpty()) return;

        Iterator<Integer> it = pendingEntities.iterator();
        while (it.hasNext()) {
            int id = it.next();
            Entity entity = world.getEntityById(id);

            // Entidade sumiu do mundo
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
            float damage    = prevHp - currentHp;

            if (damage > 0f) {
                // Cria indicador na posição do bloco + offset acima da cabeça
                Vec3 blockPos = entity.getBlockPosition();
                indicators.add(new double[]{
                    blockPos.x + 0.5,   // centro do bloco
                    blockPos.y + 2.2,   // acima da cabeça
                    blockPos.z + 0.5,
                    damage,
                    (double) System.currentTimeMillis()
                });
                it.remove();
                attackSnapshot.remove(id);
            }
            // damage == 0: dano ainda não chegou do servidor — aguarda próximo tick
        }

        // Remove indicadores expirados (segurança)
        final long now = System.currentTimeMillis();
        indicators.removeIf(ind -> (now - (long) ind[4]) > DISPLAY_MS + 500L);
    }

    // -----------------------------------------------------------------------
    // Evento: todo frame de render — desenha os textos flutuantes
    // -----------------------------------------------------------------------
    public void onRenderTick(float partialTicks) {
        if (indicators.isEmpty()) return;

        final long now = System.currentTimeMillis();
        Iterator<double[]> it = indicators.iterator();

        while (it.hasNext()) {
            double[] ind = it.next();
            long elapsed = now - (long) ind[4];

            if (elapsed > DISPLAY_MS) {
                it.remove();
                continue;
            }

            float progress = (float) elapsed / DISPLAY_MS; // 0.0 → 1.0
            float alpha    = 1.0f - progress;              // fade out

            // Posição: sobe suavemente enquanto o tempo passa
            double renderY = ind[1] + (FLOAT_SPD * progress);

            // Formata o texto do dano
            float dmg = (float) ind[3];
            String text = (dmg == (int) dmg)
                ? "-" + (int) dmg
                : "-" + String.format("%.1f", dmg);

            Vec3 pos   = new Vec3(ind[0], renderY, ind[2]);
            int  color = buildColor(255, 85, 85, alpha); // vermelho com fade

            render.text3d(text, pos, 1.4f, true, false, false, color);
        }
    }

    // -----------------------------------------------------------------------
    // Utilitário: monta um int ARGB com alpha variável
    // -----------------------------------------------------------------------
    private int buildColor(int r, int g, int b, float alpha) {
        int a = Math.max(0, Math.min(255, (int)(alpha * 255)));
        return (a << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }
}
