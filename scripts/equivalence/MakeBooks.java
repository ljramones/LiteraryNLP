import java.nio.file.*;
import org.dynamisengine.literarynlp.bench.SyntheticNovel;
import org.dynamisengine.literarynlp.source.BookJson;

public class MakeBooks {
    public static void main(String[] a) throws Exception {
        Files.writeString(Path.of(a[0], "syn100k.book.json"), BookJson.write(SyntheticNovel.generate(42, 100000, 20)));
        Files.writeString(Path.of(a[0], "syn300k.book.json"), BookJson.write(SyntheticNovel.generate(7, 300000, 30)));
        Files.writeString(Path.of(a[0], "syn20k.book.json"), BookJson.write(SyntheticNovel.generate(3, 20000, 8)));
    }
}
