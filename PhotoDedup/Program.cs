using System.Security.Cryptography;

namespace PhotoDedup;

public static class Program
{
    private const int BufferSize = 1 << 20;

    public static int Main(string[] args)
    {
        if (args.Length < 2 || args[0] is not ("--path" or "-p"))
        {
            PrintUsage();
            return 1;
        }

        var root = args[1];
        bool delete = args.Any(a => a is "--delete" or "-d");
        bool dryRun = !delete || args.Any(a => a is "--dry-run" or "-n");

        if (args.Any(a => a is "--help" or "-h"))
        {
            PrintUsage();
            return 0;
        }

        if (!Directory.Exists(root))
        {
            Console.Error.WriteLine($"Erreur : le dossier '{root}' n'existe pas ou n'est pas accessible.");
            return 1;
        }

        Console.WriteLine($"Analyse de : {root}");
        Console.WriteLine(dryRun ? "Mode simulation (aucune suppression). Utilisez --delete pour supprimer réellement."
                                : "Mode suppression ACTIVÉ.");
        Console.WriteLine();

        var sw = System.Diagnostics.Stopwatch.StartNew();

        var files = EnumerateFiles(root);
        Console.WriteLine($"{files.Count:N0} fichiers photo trouvés.");

        var bySize = files.GroupBy(f => f.Length).Where(g => g.Count() > 1).ToList();
        Console.WriteLine($"{bySize.Sum(g => g.Count()):N0} fichiers partagent une taille identique ; calcul des empreintes...");

        var byHash = new Dictionary<string, List<FileInfo>>();
        long wastedBytes = 0;
        int duplicateCount = 0;

        foreach (var group in bySize)
        {
            var hashGroups = new Dictionary<string, List<FileInfo>>();
            foreach (var file in group)
            {
                string hash;
                try
                {
                    hash = ComputeHash(file.FullName);
                }
                catch (IOException ex)
                {
                    Console.Error.WriteLine($"  Ignoré (inaccessible) : {file.FullName} — {ex.Message}");
                    continue;
                }

                if (!hashGroups.TryGetValue(hash, out var list))
                {
                    list = new List<FileInfo>();
                    hashGroups[hash] = list;
                }
                list.Add(file);
            }

            foreach (var duplicates in hashGroups.Values.Where(l => l.Count > 1))
            {
                duplicates.Sort((a, b) => string.Compare(a.FullName, b.FullName, StringComparison.Ordinal));
                byHash[duplicates[0].FullName] = duplicates;
                duplicateCount += duplicates.Count - 1;
                wastedBytes += (duplicates.Count - 1) * group.Key;
            }
        }

        if (byHash.Count == 0)
        {
            Console.WriteLine("Aucun doublon trouvé.");
            return 0;
        }

        Console.WriteLine();
        foreach (var (keep, duplicates) in byHash)
        {
            Console.WriteLine($"Doublons de : {keep}");
            foreach (var dup in duplicates.Skip(1))
            {
                Console.WriteLine($"    - {dup.FullName}");
                if (!dryRun)
                {
                    try
                    {
                        File.Delete(dup.FullName);
                        Console.WriteLine("      supprimé.");
                    }
                    catch (Exception ex)
                    {
                        Console.Error.WriteLine($"      ÉCHEC de suppression : {ex.Message}");
                    }
                }
            }
        }

        Console.WriteLine();
        Console.WriteLine($"{duplicateCount:N0} doublons, {wastedBytes / (1024.0 * 1024.0):N1} Mo récupérables.");
        Console.WriteLine($"Terminé en {sw.Elapsed.TotalSeconds:N1}s.");
        return 0;
    }

    private static readonly HashSet<string> PhotoExtensions = new(StringComparer.OrdinalIgnoreCase)
    {
        ".jpg", ".jpeg", ".png", ".gif", ".bmp", ".tiff", ".tif",
        ".heic", ".webp", ".raw", ".cr2", ".nef", ".arw", ".dng", ".avif",
    };

    private static List<FileInfo> EnumerateFiles(string root)
    {
        var result = new List<FileInfo>();
        var options = new EnumerationOptions
        {
            IgnoreInaccessible = true,
            RecurseSubdirectories = true,
        };

        foreach (var file in new DirectoryInfo(root).EnumerateFiles("*", options))
        {
            if (!PhotoExtensions.Contains(file.Extension.ToLowerInvariant()))
                continue;
            if ((file.Attributes & FileAttributes.Hidden) != 0)
                continue;
            result.Add(file);
        }
        return result;
    }

    private static string ComputeHash(string path)
    {
        using var stream = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read, BufferSize, FileOptions.SequentialScan);
        Span<byte> hash = stackalloc byte[32];
        if (!SHA256.TryHashData(stream, hash, out int written) || written != 32)
            throw new IOException("Échec du calcul SHA-256.");
        return Convert.ToHexString(hash);
    }

    private static void PrintUsage()
    {
        Console.WriteLine("""
            PhotoDedup — suppression des photos en double (comparaison par contenu, SHA-256)

            Utilisation :
              PhotoDedup --path <dossier> [options]

            Options :
              --path,  -p        Dossier racine à analyser (ex. le montage NAS)
              --dry-run, -n      Simulation uniquement (défaut) : liste sans supprimer
              --delete, -d      Supprimer réellement les doublons
              --help,  -h       Afficher cette aide

            Règle de conservation : dans chaque groupe identique, le fichier dont le
            chemin est le premier alphabétiquement est conservé, les autres sont supprimés.

            Exemples :
              dotnet run --project PhotoDedup -- --path /mnt/nas/Photos
              dotnet run --project PhotoDedup -- --path /mnt/nas/Photos --delete
            """);
    }
}
