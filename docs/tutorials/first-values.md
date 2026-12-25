# Work with your first values

In this tutorial you write a small program that names a tag, makes values for it and reads a status. You see how the
library refuses a value or a name that is not correct. You need no network and no device.

You need JDK 21 or later and Maven 3.9 or later.

## 1. Make a project

Make a Maven project and add the dependency `ethip-client`, as
[its README](https://github.com/monindo/ethip-java-client#add-the-dependency) shows. It brings `ethip-common`, the
library of this tutorial.

## 2. Write the program

Save this text as `FirstValues.java`, in the Java source directory of the project:

```java
import com.monindo.protocol.ethip.CipStatus;
import com.monindo.protocol.ethip.CipType;
import com.monindo.protocol.ethip.CipValue;
import com.monindo.protocol.ethip.TagName;
import com.monindo.protocol.ethip.TagValue;
import java.util.List;

public final class FirstValues {

    public static void main(String[] args) {
        TagName speed = new TagName("Program:Main.Fans[2].Speed");
        System.out.println(speed + " has " + speed.segments().size() + " segments");

        TagValue one = TagValue.of(CipType.DINT, 1450);
        TagValue two = new TagValue(List.of(
                new CipValue.Floating(CipType.REAL, 21.5), new CipValue.Floating(CipType.REAL, 19.0)));
        print(one);
        print(two);

        try {
            TagValue.of(CipType.INT, 40_000);
        } catch (IllegalArgumentException e) {
            System.out.println("40000 is refused: an INT has 16 bits");
        }
        try {
            new TagName("Fans[two]");
        } catch (IllegalArgumentException e) {
            System.out.println("Fans[two] is refused: an index is a number");
        }

        CipStatus status = CipStatus.of(0x05);
        System.out.println("status 0x05 is a success: " + status.isSuccess());
    }

    private static void print(TagValue tag) {
        for (CipValue value : tag.elements()) {
            String text = switch (value) {
                case CipValue.Bool b -> "BOOL " + b.value();
                case CipValue.Integral i -> i.type() + " " + i.value();
                case CipValue.Floating f -> f.type() + " " + f.value();
                case CipValue.Structure s -> "structure of " + s.data().length() + " bytes";
            };
            System.out.println(text);
        }
    }
}
```

## 3. Run it

Run the program. It prints:

```text
Program:Main.Fans[2].Speed has 4 segments
DINT 1450
REAL 21.5
REAL 19.0
40000 is refused: an INT has 16 bits
Fans[two] is refused: an index is a number
status 0x05 is a success: false
```

## 4. Look at what happened

- A **tag** is a named variable of a controller. `TagName` checks the name and splits it into segments: the program,
  the array, the index and the member.
- `TagValue` holds one or more values of one type. A client gives you a `TagValue` when it reads a tag.
- `CipValue` has four kinds. The `switch` must handle all of them: the compiler tells you when one is missing.
- `CipStatus` is the answer of a device to a request. Status 0 is a success. Status 0x05 says that the tag or the
  object does not exist.

## 5. Read a boolean

1. Add the line `print(new TagValue(List.of(new CipValue.Bool(true))));` after `print(two);`.
2. Run the program again. It also prints `BOOL true`.

## Next steps

- [Types of ethip-common](../reference/types.md): all shared types.
- Read a real tag with [ethip-java-client](https://github.com/monindo/ethip-java-client).
- Serve your own tags with [ethip-java-server](https://github.com/monindo/ethip-java-server).
