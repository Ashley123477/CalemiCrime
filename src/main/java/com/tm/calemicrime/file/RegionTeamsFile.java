package com.tm.calemicrime.file;

import com.google.gson.reflect.TypeToken;
import com.tm.calemicrime.team.RegionTeam;
import com.tm.calemicrime.util.FileHelper;

import java.util.ArrayList;
import java.util.List;

public class RegionTeamsFile {

    public static ArrayList<RegionTeam> teams;

    public static void init() { reload(); }

    public static boolean reload() {
        try {
            teams = FileHelper.readFileOrCreate("RegionTeams", new ArrayList<>(), new TypeToken<ArrayList<RegionTeam>>(){},
                    RegionTeamsFile::valid);
            return true;
        } catch (RuntimeException failure) {
            if (teams == null) throw failure;
            com.mojang.logging.LogUtils.getLogger().error("RegionTeams reload rejected; keeping previous values", failure);
            return false;
        }
    }

    private static boolean valid(ArrayList<RegionTeam> candidates) {
        var ids = new java.util.HashSet<java.util.UUID>();
        var players = new java.util.HashSet<java.util.UUID>();
        var names = new java.util.HashSet<String>();
        for (var team : candidates) {
            if (team == null || team.getId() == null || !ids.add(team.getId()) || team.getName() == null
                    || team.getName().isBlank() || !names.add(team.getName()) || team.getMembers() == null
                    || team.getInvited() == null || team.getAllies() == null) return false;
            for (var member : team.getMembers()) {
                if (!validPlayer(member) || !players.add(member.getID())) return false;
            }
            if (!team.getInvited().stream().allMatch(RegionTeamsFile::validPlayer)
                    || !team.getAllies().stream().allMatch(RegionTeamsFile::validPlayer)) return false;
        }
        return true;
    }

    private static boolean validPlayer(com.tm.calemicrime.team.RegionTeamPlayer player) {
        return player != null && player.getID() != null && player.getName() != null && !player.getName().isBlank();
    }

    public static void save() {

        List<RegionTeam> teamsToRemove = new ArrayList<>();

        for (RegionTeam team : teams) {

            if (team.getMembers().isEmpty()) {
                teamsToRemove.add(team);
            }
        }

        teams.removeAll(teamsToRemove);

        FileHelper.saveToFile("RegionTeams", teams);
    }
}
