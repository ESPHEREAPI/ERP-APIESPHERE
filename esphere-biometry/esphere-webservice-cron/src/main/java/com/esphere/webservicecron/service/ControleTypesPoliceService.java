package com.esphere.webservicecron.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ControleTypesPoliceService {
    private final JdbcTemplate jdbc;
    public record Reference(String code, String libelle) {}
    public record Configuration(String code, Integer groupe) {}
    public record TypeControle(String code, String libelle, String groupesAbsents, String groupesPresents,
                               String codesSources) {}
    public record Bilan(String souscripteur, List<Integer> groupes, long sansGroupe,
                        int configures, int referenceTotal, List<TypeControle> absents,
                        List<TypeControle> partiels, List<TypeControle> presents) {}

    public Bilan verifier(String police) {
        var references = jdbc.query("SELECT id, nom FROM dbx45ty_type_prestation ORDER BY nom, id",
                (rs, n) -> new Reference(rs.getString(1), rs.getString(2)));
        var configurations = jdbc.query("SELECT type_prestation_id, groupe FROM dbx45ty_taux_prestation WHERE police = ?",
                (rs, n) -> new Configuration(rs.getString(1), rs.getObject(2, Integer.class)), police);
        var groupes = jdbc.queryForList("SELECT DISTINCT groupe FROM dbx45ty_adherent WHERE police = ? AND groupe IS NOT NULL",
                Integer.class, police);
        Long sansGroupe = jdbc.queryForObject("SELECT COUNT(*) FROM dbx45ty_adherent WHERE police = ? AND groupe IS NULL", Long.class, police);
        String souscripteur = jdbc.queryForObject("SELECT MAX(NULLIF(TRIM(souscripteur), '')) FROM dbx45ty_adherent WHERE police = ?", String.class, police);
        return comparer(references, configurations, groupes, sansGroupe == null ? 0 : sansGroupe, souscripteur);
    }

    public static Bilan comparer(List<Reference> references, List<Configuration> configurations,
                                List<Integer> groupesAssures, long sansGroupe, String souscripteur) {
        var groupes = new TreeSet<>(groupesAssures);
        var referentiel = new TreeMap<String, Reference>();
        var sources = new TreeMap<String, Set<String>>();
        for (Reference r : references) {
            String code = CorrespondanceTypesPrestation.codeComparaison(r.code());
            if (code.isBlank()) continue;
            if (!referentiel.containsKey(code) || code.equals(r.code())) referentiel.put(code, new Reference(code, r.libelle()));
            if (!code.equals(r.code())) sources.computeIfAbsent(code, k -> new TreeSet<>()).add(r.code());
        }
        Map<String, Set<Integer>> couverture = new HashMap<>();
        for (Configuration c : configurations) {
            if (c.groupe() == null) continue;
            groupes.add(c.groupe());
            couverture.computeIfAbsent(CorrespondanceTypesPrestation.codeComparaison(c.code()), k -> new TreeSet<>()).add(c.groupe());
        }
        List<TypeControle> absents = new ArrayList<>(), partiels = new ArrayList<>(), presents = new ArrayList<>();
        if (!groupes.isEmpty()) for (var r : referentiel.values()) {
            var disponibles = couverture.getOrDefault(r.code(), Set.of());
            var manquants = new TreeSet<>(groupes); manquants.removeAll(disponibles);
            var ligne = new TypeControle(r.code(), r.libelle(), joindre(manquants), joindre(disponibles),
                    String.join(", ", sources.getOrDefault(r.code(), Set.of())));
            if (disponibles.isEmpty()) absents.add(ligne);
            else if (!manquants.isEmpty()) partiels.add(ligne);
            else presents.add(ligne);
        }
        Comparator<TypeControle> ordre = Comparator.comparing(t -> t.libelle() == null ? t.code() : t.libelle());
        absents.sort(ordre); partiels.sort(ordre); presents.sort(ordre);
        return new Bilan(souscripteur, List.copyOf(groupes), sansGroupe, partiels.size() + presents.size(),
                referentiel.size(), absents, partiels, presents);
    }
    private static String joindre(Collection<Integer> groupes) {
        return groupes.stream().sorted().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
